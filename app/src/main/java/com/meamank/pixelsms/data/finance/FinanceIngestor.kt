package com.meamank.pixelsms.data.finance

import com.meamank.pixelsms.data.db.AccountDao
import com.meamank.pixelsms.data.db.AccountEntity
import com.meamank.pixelsms.data.db.ReminderDao
import com.meamank.pixelsms.data.db.ReminderEntity
import com.meamank.pixelsms.data.db.TransactionDao
import com.meamank.pixelsms.data.db.TransactionEntity
import com.meamank.pixelsms.data.repository.TransactionDeduplication
import com.meamank.pixelsms.domain.model.AccountType
import com.meamank.pixelsms.domain.model.CurrencyCatalog
import com.meamank.pixelsms.domain.model.ParsedReminder
import com.meamank.pixelsms.domain.model.ParsedTransaction
import com.meamank.pixelsms.domain.parser.BalanceStatement
import com.meamank.pixelsms.domain.parser.ReminderParser
import com.meamank.pixelsms.domain.parser.SenderNameResolver
import com.meamank.pixelsms.domain.parser.TotalLimitStatement
import com.meamank.pixelsms.domain.parser.TransactionParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Persists finance rows derived from SMS.
 *
 * This is ClearSMS's ingestion pipeline (the parser-driven half of
 * `MessageRepositoryImpl.persistDerived` and its account/dedup helpers),
 * ported onto Android's SMS provider instead of ClearSMS's message table:
 * the same parser output, the same dedup tiers, the same account-resolution
 * guardrails, the same timestamp ordering rules.
 */
class FinanceIngestor(
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao,
    private val reminderDao: ReminderDao,
    private val transactionParser: TransactionParser = TransactionParser(),
    private val reminderParser: ReminderParser = ReminderParser(),
) {
    /** Derives and persists every finance row carried by one SMS. */
    suspend fun ingest(message: FinanceSms) {
        val timestampMs = message.date
        val evalBody = message.body.take(MAX_EVAL_BODY_LENGTH)
        val messageDate =
            Instant
                .ofEpochMilli(timestampMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()

        val parsed = transactionParser.parse(message.address, evalBody)
        val transaction =
            when {
                transactionParser.isStatementNotice(evalBody) -> null
                transactionParser.isFailedPayment(evalBody) -> null
                transactionParser.isPaymentRequestNotice(evalBody) -> null
                transactionParser.isPayoutInFlight(evalBody) -> null
                transactionParser.isRetirementUnitsEcho(evalBody) -> null
                else -> parsed
            }

        if (transaction != null && transactionDao.findByRawSmsId(message.id) == null) {
            persistTransaction(transaction, message.id, timestampMs, evalBody)
        }

        // Balance-only messages update the account WITHOUT fabricating a
        // transaction row; they are only considered when no transaction exists.
        if (transaction == null) {
            transactionParser.parseBalanceStatement(message.address, evalBody)?.let { statement ->
                persistBalance(statement, timestampMs, evalBody)
            }
        }

        transactionParser.parseTotalLimit(message.address, evalBody)?.let { statement ->
            persistTotalLimit(statement, timestampMs, evalBody)
        }

        deriveReminder(message, evalBody, messageDate, timestampMs)?.let { reminder ->
            if (reminderDao.findByRawSmsId(message.id) == null) {
                reminderDao.insert(
                    ReminderEntity(
                        type = reminder.type,
                        dueDate = reminder.dueDate?.toEpochMs(),
                        totalDue = reminder.totalDue,
                        minDue = reminder.minDue,
                        currency = transactionParser.currencyOf(evalBody),
                        accountLast4 = reminder.accountLast4,
                        bankName = reminder.bankName,
                        label = reminder.label,
                        rawSmsId = message.id,
                        createdAt = timestampMs,
                        dismissedAt = null,
                    ),
                )
            }
        }
    }

    private fun deriveReminder(
        message: FinanceSms,
        evalBody: String,
        messageDate: LocalDate,
        timestampMs: Long,
    ): ParsedReminder? =
        reminderParser
            .parse(message.address, evalBody, messageDate)
            ?.takeIf {
                it.dueDate != null ||
                    (it.totalDue != null && reminderParser.isGeneratedBillNotice(evalBody))
            }

    private suspend fun persistBalance(
        statement: BalanceStatement,
        timestampMs: Long,
        body: String,
    ) {
        val canonicalBank = SenderNameResolver.canonicalize(statement.bankName).orEmpty()
        if (!SenderNameResolver.isPlausibleIssuer(canonicalBank, body)) return
        val accountNumber =
            statement.accountLast4
                ?: soleRetirementAccountNumber(canonicalBank)
                ?: return
        upsertAccountBalance(
            accountNumber = accountNumber,
            bankName = canonicalBank,
            accountType = statement.accountType,
            balance = statement.balance,
            timestampMs = timestampMs,
        )
    }

    private suspend fun persistTotalLimit(
        statement: TotalLimitStatement,
        timestampMs: Long,
        body: String,
    ) {
        val accountNumber = statement.accountLast4 ?: return
        val canonicalBank = SenderNameResolver.canonicalize(statement.bankName).orEmpty()
        if (!SenderNameResolver.isPlausibleIssuer(canonicalBank, body)) return
        upsertAccountBalance(
            accountNumber = accountNumber,
            bankName = canonicalBank,
            accountType = AccountType.CREDIT_CARD,
            balance = null,
            timestampMs = timestampMs,
            totalLimit = statement.totalLimit,
        )
    }

    private suspend fun persistTransaction(
        tx: ParsedTransaction,
        messageId: Long,
        timestampMs: Long,
        body: String,
    ) {
        val accountNumber = tx.accountLast4 ?: ""
        val canonicalBank = SenderNameResolver.canonicalize(tx.bankName).orEmpty()
        // Account-creation guardrail: only a plausible financial institution
        // or wallet may own an account row. The body is passed so an
        // uncurated co-op bank named in its own "<NAME> a/c" phrase
        // ("NKGSB a/c X788") is accepted, while a merchant still is not.
        val bankName =
            if (SenderNameResolver.isPlausibleIssuer(canonicalBank, body)) canonicalBank else ""
        val unlinked =
            TransactionEntity(
                amount = tx.amount,
                currency = tx.currency,
                type = tx.type,
                merchantName = tx.merchantName,
                accountNumber = accountNumber,
                bankName = bankName,
                accountId = null,
                timestamp = timestampMs,
                balance = tx.balance,
                referenceNumber = tx.referenceNumber,
                category = tx.merchantCategory,
                rawSmsId = messageId,
            )
        val duplicate = findExistingDuplicate(unlinked)
        when {
            duplicate == null -> {
                val accountId = resolveAccountId(tx, accountNumber, bankName, timestampMs)
                transactionDao.insert(unlinked.copy(accountId = accountId))
            }

            duplicate.bankName.isNotEmpty() && bankName.isNotEmpty() && duplicate.bankName != bankName -> {
                collapseCrossBankEcho(duplicate, unlinked, tx, timestampMs)
            }

            else -> {
                val accountId = resolveAccountId(tx, accountNumber, bankName, timestampMs)
                val candidate = unlinked.copy(accountId = accountId)
                transactionDao.update(
                    TransactionDeduplication.collapse(duplicate, candidate).copy(id = duplicate.id),
                )
            }
        }
    }

    private suspend fun findExistingDuplicate(candidate: TransactionEntity): TransactionEntity? {
        val normalizedRef = TransactionDeduplication.normalizedReference(candidate.referenceNumber)
        val byReference =
            if (normalizedRef != null) {
                transactionDao.findByReference(normalizedRef, candidate.accountNumber)
            } else {
                emptyList()
            }
        val nearby =
            transactionDao.findNearby(
                amount = candidate.amount,
                type = candidate.type,
                accountNumber = candidate.accountNumber,
                fromTs = candidate.timestamp - TransactionDeduplication.NEAR_DUPLICATE_WINDOW_MS,
                toTs = candidate.timestamp + TransactionDeduplication.NEAR_DUPLICATE_WINDOW_MS,
            )
        for (existing in (byReference + nearby).distinctBy { it.id }) {
            val duplicate =
                when {
                    TransactionDeduplication.isReferenceDuplicate(existing, candidate) -> true
                    TransactionDeduplication.isNearDuplicateAlert(existing, candidate) -> true
                    TransactionDeduplication.isCrossBankReferenceEcho(existing, candidate) -> true
                    TransactionDeduplication.isCrossBankNearEcho(existing, candidate) -> {
                        !bothBanksHoldTail(existing, candidate)
                    }

                    else -> false
                }
            if (duplicate) return existing
        }
        return null
    }

    private suspend fun bothBanksHoldTail(
        existing: TransactionEntity,
        candidate: TransactionEntity,
    ): Boolean {
        val existingEvidence =
            transactionDao.countByBankAndTail(existing.bankName, existing.accountNumber, existing.id)
        if (existingEvidence == 0) return false
        val candidateEvidence =
            transactionDao.countByBankAndTail(candidate.bankName, candidate.accountNumber, existing.id)
        return candidateEvidence > 0
    }

    private suspend fun resolveAccountId(
        tx: ParsedTransaction,
        accountNumber: String,
        bankName: String,
        timestampMs: Long,
    ): Long? =
        when {
            accountNumber.isEmpty() -> issuerKeyedAccountId(tx, bankName, timestampMs)
            bankName.isNotEmpty() -> upsertAccount(tx, accountNumber, bankName, timestampMs)
            else -> soleAccountIdForTail(accountNumber, tx.accountType)
        }

    private suspend fun collapseCrossBankEcho(
        existing: TransactionEntity,
        candidate: TransactionEntity,
        tx: ParsedTransaction,
        timestampMs: Long,
    ): Long? {
        val existingEvidence =
            transactionDao.countByBankAndTail(existing.bankName, existing.accountNumber, existing.id)
        val candidateEvidence =
            transactionDao.countByBankAndTail(candidate.bankName, candidate.accountNumber, existing.id)
        val winner =
            TransactionDeduplication.crossBankSurvivor(existing, candidate, existingEvidence, candidateEvidence)
        val loser = if (winner === existing) candidate else existing
        val accountId =
            winner.accountId
                ?: upsertAccountBalance(
                    accountNumber = winner.accountNumber,
                    bankName = winner.bankName,
                    accountType = tx.accountType,
                    balance = winner.balance,
                    timestampMs = timestampMs,
                    currency = if (winner.balance != null) CurrencyCatalog.INR_CODE else winner.currency,
                )
        transactionDao.update(
            TransactionDeduplication
                .collapseCrossBank(winner, loser)
                .copy(id = existing.id, accountId = accountId),
        )
        val orphanId = if (loser === existing) existing.accountId else null
        orphanId?.let { id ->
            if (id == accountId) return@let
            val account = accountDao.findById(id) ?: return@let
            if (transactionDao.countByAccountId(id, existing.id) > 0) return@let
            if (account.lastKnownBalance != null || account.creditLimit != null || account.availableLimit != null) return@let
            accountDao.deleteById(id)
        }
        return accountId
    }

    private suspend fun upsertAccount(
        tx: ParsedTransaction,
        accountNumber: String,
        bankName: String,
        timestampMs: Long,
    ): Long =
        upsertAccountBalance(
            accountNumber,
            bankName,
            tx.accountType,
            tx.balance,
            timestampMs,
            tx.availableLimit,
            currency = if (tx.balance != null || tx.availableLimit != null) CurrencyCatalog.INR_CODE else tx.currency,
        )

    private suspend fun soleAccountIdForTail(
        accountNumber: String,
        accountType: AccountType,
    ): Long? {
        val named = accountDao.findByNumber(accountNumber).filter { it.bankName.isNotBlank() }
        if (named.isEmpty() || named.map { it.bankName }.distinct().size > 1) return null
        return (named.firstOrNull { it.type == accountType } ?: named.first()).id
    }

    private suspend fun soleRetirementAccountNumber(bankName: String): String? {
        if (!SenderNameResolver.isRetirementIssuer(bankName)) return null
        return accountDao.findByBank(bankName).singleOrNull()?.accountNumber
    }

    private suspend fun issuerKeyedAccountId(
        tx: ParsedTransaction,
        bankName: String,
        timestampMs: Long,
    ): Long? {
        if (bankName.isEmpty()) return null
        val ownedType =
            when {
                tx.accountType == AccountType.CREDIT_CARD && SenderNameResolver.isCardProductIssuer(bankName) -> {
                    AccountType.CREDIT_CARD
                }

                tx.accountType == AccountType.WALLET && SenderNameResolver.isWalletIssuer(bankName) -> {
                    AccountType.WALLET
                }

                else -> return null
            }
        val owned = accountDao.findByBank(bankName).filter { it.type == ownedType }
        return when {
            owned.size > 1 -> null

            owned.size == 1 -> {
                upsertAccountBalance(
                    accountNumber = owned.single().accountNumber,
                    bankName = bankName,
                    accountType = ownedType,
                    balance = tx.balance,
                    timestampMs = timestampMs,
                    availableLimit = tx.availableLimit,
                )
            }

            else -> {
                upsertAccountBalance(
                    accountNumber = SenderNameResolver.syntheticAccountKey(bankName),
                    bankName = bankName,
                    accountType = ownedType,
                    balance = tx.balance,
                    timestampMs = timestampMs,
                    availableLimit = tx.availableLimit,
                )
            }
        }
    }

    private suspend fun upsertAccountBalance(
        accountNumber: String,
        bankName: String,
        accountType: AccountType,
        balance: Double?,
        timestampMs: Long,
        availableLimit: Double? = null,
        totalLimit: Double? = null,
        currency: String = CurrencyCatalog.INR_CODE,
    ): Long {
        val carriesFigure = balance != null || availableLimit != null || totalLimit != null
        val existing = accountDao.find(accountNumber, bankName)
        if (existing == null) {
            val blank = if (bankName.isNotEmpty()) accountDao.findBlankBank(accountNumber, accountType) else null
            if (blank != null) {
                accountDao.update(
                    blank.copy(
                        bankName = bankName,
                        lastKnownBalance =
                            if (timestampMs >= blank.lastUpdated) balance ?: blank.lastKnownBalance else blank.lastKnownBalance,
                        availableLimit =
                            if (timestampMs >= blank.lastUpdated) availableLimit ?: blank.availableLimit else blank.availableLimit,
                        creditLimit =
                            if (timestampMs >= blank.lastUpdated) totalLimit ?: blank.creditLimit else blank.creditLimit,
                        currency = if (timestampMs >= blank.lastUpdated && carriesFigure) currency else blank.currency,
                        lastUpdated = maxOf(timestampMs, blank.lastUpdated),
                    ),
                )
                return blank.id
            }
            return accountDao.insert(
                AccountEntity(
                    accountNumber = accountNumber,
                    bankName = bankName,
                    type = accountType,
                    currency = currency,
                    lastKnownBalance = balance,
                    availableLimit = availableLimit,
                    creditLimit = totalLimit,
                    lastUpdated = timestampMs,
                ),
            )
        }
        if (timestampMs >= existing.lastUpdated) {
            accountDao.update(
                existing.copy(
                    lastKnownBalance = balance ?: existing.lastKnownBalance,
                    availableLimit = availableLimit ?: existing.availableLimit,
                    creditLimit = totalLimit ?: existing.creditLimit,
                    currency = if (carriesFigure) currency else existing.currency,
                    lastUpdated = timestampMs,
                ),
            )
        }
        return existing.id
    }

    private fun LocalDate.toEpochMs(): Long = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private companion object {
        /** Same evaluation cap as ClearSMS's categorizer. */
        const val MAX_EVAL_BODY_LENGTH = 1000
    }
}
