package com.meamank.pixelsms.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meamank.pixelsms.data.db.AccountEntity
import com.meamank.pixelsms.data.db.TransactionEntity
import com.meamank.pixelsms.data.prefs.SettingsRepository
import com.meamank.pixelsms.data.repository.FinanceRepository
import com.meamank.pixelsms.di.IoDispatcher
import com.meamank.pixelsms.domain.model.AccountType
import com.meamank.pixelsms.domain.model.CurrencyCatalog
import com.meamank.pixelsms.domain.model.FinanceTab
import com.meamank.pixelsms.domain.model.FinanceView
import com.meamank.pixelsms.ui.navigation.PillConfig
import com.meamank.pixelsms.ui.navigation.activePill
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** One credit card with its derived display figures (see [CreditCardFigures]). */
data class CreditCardItem(
    val account: AccountEntity,
    val figures: CardFigures,
)

data class FinanceUiState(
    val monthNet: Double = 0.0,
    val monthDebits: Double = 0.0,
    val monthCredits: Double = 0.0,
    /** Counted transactions inside the current month (all / debit / credit). */
    val monthTxCount: Int = 0,
    val monthDebitCount: Int = 0,
    val monthCreditCount: Int = 0,
    /** Rows excluded from the totals (self-transfers, card-bill payments). */
    val monthExcludedCount: Int = 0,
    val monthExcludedTotal: Double = 0.0,
    /** ISO code every month figure is in (the month's dominant currency). */
    val monthCurrency: String = CurrencyCatalog.INR_CODE,
    /** Counted rows in other currencies - reported beside the total, never summed into it. */
    val monthOtherCurrencyCount: Int = 0,
    /**
     * Sum of deposit-account balances in [totalBalanceCurrency], or null when
     * no account has reported a balance yet (the Overview hero shows "—").
     */
    val totalBalance: Double? = null,
    val totalBalanceCurrency: String = CurrencyCatalog.INR_CODE,
    /** Accounts holding a balance in another currency, never added to [totalBalance]. */
    val totalBalanceOtherCurrencyCount: Int = 0,
    /** Newest account update / transaction timestamp, for the hero's "Updated …" line. */
    val lastUpdatedMs: Long? = null,
    /**
     * This month's spending per category for the Overview "Spend Breakdown" -
     * debit rows only, same exclusions and currency as the month totals.
     */
    val categorySpending: List<CategorySpend> = emptyList(),
    val bankAccounts: List<AccountEntity> = emptyList(),
    /** Accounts with no update for over a year - behind "Show older". */
    val staleBankAccounts: List<AccountEntity> = emptyList(),
    val creditCards: List<CreditCardItem> = emptyList(),
    /** Cards with no update for over a year - behind "Show older". */
    val staleCreditCards: List<CreditCardItem> = emptyList(),
    val cardsAboveSafeLimit: Int = 0,
    /** Bounded page of newest transactions - grows via "load more". */
    val latestTransactions: List<TransactionEntity> = emptyList(),
    /** All prepaid-recharge transactions, newest first (Recharges pill). */
    val rechargeTransactions: List<TransactionEntity> = emptyList(),
    /** True while more transactions exist beyond the current page. */
    val hasMoreTransactions: Boolean = false,
    /** True while the next requested page is still resolving. */
    val isLoadingMore: Boolean = false,
    /** Badge counts per pill: accounts / cards / transactions this month. */
    val pillCounts: Map<FinanceTab, Int> = emptyMap(),
    /** True month totals across ALL transactions - not just the loaded page. */
    val transactionMonthCounts: Map<YearMonth, Int> = emptyMap(),
    /**
     * Pill order and hidden set configured in Settings, resolved by the
     * mechanism shared with the Inbox and Alerts rows: [PillConfig.visible]
     * is what the row renders, [PillConfig.showsRow] false removes the row.
     */
    val pills: PillConfig<FinanceTab> = PillConfig(FinanceTab.entries.toList()),
    /** Cards (elevated tiles) or a compact list for accounts and credit cards. */
    val financeView: FinanceView = FinanceView.CARDS,
    /** Mirrors Settings → Appearance → Show logos and contact photos. */
    val showRichAvatars: Boolean = true,
    /** True when Settings → Privacy → Show balance is OFF (masking active). */
    val balanceGated: Boolean = false,
    /** True when balances may render: setting ON, or unlocked this session. */
    val balancesRevealed: Boolean = true,
    val loaded: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(
    private val financeRepository: FinanceRepository,
    private val settingsRepository: SettingsRepository,
    private val messageLookup: MessageLookup,
    private val balanceVisibility: BalanceVisibility,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
        /**
         * Pill selection for this session. Opens on the user's chosen
         * default (Settings → Finance → Default Finance filter); a pill tap
         * overrides it for the current session only, so browsing the pills
         * never rewrites the deliberately chosen default.
         */
        private val tabOverride = MutableStateFlow<FinanceTab?>(null)

        /** The Settings-side pill customisation (order + hidden set), resolved for rendering. */
        private val pillConfig: Flow<PillConfig<FinanceTab>> =
            combine(settingsRepository.financePillOrder, settingsRepository.financeHiddenPills) { order, hidden ->
                PillConfig(FinanceTab.entries.toList(), order, hidden)
            }

        /**
         * The tab whose section the screen shows, constrained to the VISIBLE
         * pills by the shared [activePill] guard: a hidden pill can never
         * stay selected (a default filter pointing at a hidden tab, or hiding
         * the tab currently open). Unlike the Inbox and Alerts, Finance has
         * no unfiltered view - the pills are tabs over different sections -
         * so the fallback is the first visible tab, and null (no section,
         * month summary only) once every pill is hidden. The raw selection is
         * kept as chosen, so un-hiding the pill restores it.
         */
        val selectedTab: StateFlow<FinanceTab?> =
            combine(settingsRepository.defaultFinanceFilter, tabOverride, pillConfig) { default, override, config ->
                activePill(override ?: default, config.visible, fallback = config.visible.firstOrNull())
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceTab.OVERVIEW)

        /** Growing LIMIT for the latest-transactions page. */
        private val txLimit = MutableStateFlow(TransactionPaging.PAGE_SIZE)
        private val loadingMore = MutableStateFlow(false)

        /**
         * "Show older" disclosure per section - deliberately NOT persisted:
         * dormant rows should re-collapse on the next session, the state
         * only survives recomposition and config changes within one.
         */
        private val showOlderAccountsFlow = MutableStateFlow(false)
        val showOlderAccounts: StateFlow<Boolean> = showOlderAccountsFlow

        private val showOlderCardsFlow = MutableStateFlow(false)
        val showOlderCards: StateFlow<Boolean> = showOlderCardsFlow

        fun toggleShowOlderAccounts() {
            showOlderAccountsFlow.value = !showOlderAccountsFlow.value
        }

        fun toggleShowOlderCards() {
            showOlderCardsFlow.value = !showOlderCardsFlow.value
        }

        val uiState: StateFlow<FinanceUiState> =
            combine(
                txLimit
                    .flatMapLatest { limit ->
                        combine(
                            financeRepository.observeTransactions(),
                            financeRepository.observeAccounts(),
                            financeRepository.observeLatestTransactions(limit),
                        ) { transactions, accounts, page ->
                            buildState(transactions, accounts, page)
                        }
                    }.onEach { state ->
                        // The requested page arrived (or the list is exhausted) - clear the pending flag.
                        val satisfied = state.latestTransactions.size >= txLimit.value || !state.hasMoreTransactions
                        if (satisfied) loadingMore.value = false
                    },
                loadingMore,
                settingsRepository.showRichAvatars,
                settingsRepository.showBalance,
                balanceVisibility.revealed,
            ) { state, pending, richAvatars, showBalance, revealed ->
                state.copy(
                    isLoadingMore =
                        pending &&
                            state.hasMoreTransactions &&
                            state.latestTransactions.size < txLimit.value,
                    showRichAvatars = richAvatars,
                    balanceGated = !showBalance,
                    balancesRevealed = showBalance || revealed,
                )
            }.flowOn(ioDispatcher)
                .combine(pillConfig) { state, pills -> state.copy(pills = pills) }
                .combine(settingsRepository.financeView) { state, view -> state.copy(financeView = view) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceUiState())

        private fun buildState(
            transactions: List<TransactionEntity>,
            accounts: List<AccountEntity>,
            page: List<TransactionEntity>,
        ): FinanceUiState {
            val zone = ZoneId.systemDefault()
            val currentMonth = YearMonth.now(zone)
            val monthTxs =
                transactions.filter {
                    YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) == currentMonth
                }
            val cards =
                accounts
                    .filter { it.type == AccountType.CREDIT_CARD }
                    .map { account ->
                        CreditCardItem(
                            account = account,
                            figures =
                                CreditCardFigures.compute(
                                    availableLimit = account.availableLimit,
                                    lastKnownBalance = account.lastKnownBalance,
                                    totalLimit = account.creditLimit,
                                ),
                        )
                    }
            val total = transactions.size
            // Headline totals go through MonthSummary so self-transfers and
            // card-bill payments are not double counted (see its kdoc).
            val cardIdentity = MonthSummary.cardIdentity(accounts)
            val monthTotals = MonthSummary.compute(monthTxs, cardIdentity)
            val nowMs = System.currentTimeMillis()
            val accountSplit =
                StaleAccounts.partition(
                    items = accounts.filter { it.type != AccountType.CREDIT_CARD },
                    nowMs = nowMs,
                ) { it.lastUpdated }
            val cardSplit = StaleAccounts.partition(items = cards, nowMs = nowMs) { it.account.lastUpdated }
            val balanceTotals = BalanceSummary.of(accountSplit.active)
            return FinanceUiState(
                monthNet = monthTotals.net,
                monthDebits = monthTotals.debits,
                monthCredits = monthTotals.credits,
                monthTxCount = monthTotals.txCount,
                monthDebitCount = monthTotals.debitCount,
                monthCreditCount = monthTotals.creditCount,
                monthExcludedCount = monthTotals.excludedCount,
                monthExcludedTotal = monthTotals.excludedTotal,
                monthCurrency = monthTotals.currency,
                monthOtherCurrencyCount = monthTotals.otherCurrencyCount,
                totalBalance = balanceTotals?.amount,
                totalBalanceCurrency = balanceTotals?.currency ?: BalanceSummary.DEFAULT_CURRENCY,
                totalBalanceOtherCurrencyCount = balanceTotals?.otherCurrencyCount ?: 0,
                lastUpdatedMs =
                    (accounts.map { it.lastUpdated } + transactions.map { it.timestamp })
                        .maxOrNull(),
                categorySpending = SpendingBreakdown.byCategory(monthTxs, cardIdentity, monthTotals.currency),
                bankAccounts = accountSplit.active,
                staleBankAccounts = accountSplit.stale,
                creditCards = cardSplit.active,
                staleCreditCards = cardSplit.stale,
                cardsAboveSafeLimit = Utilization.countAboveSafeLimit(cards.map { it.figures.utilization }),
                latestTransactions = page,
                rechargeTransactions =
                    transactions
                        .filter(RechargeTransactions::isRecharge)
                        .sortedByDescending { it.timestamp },
                hasMoreTransactions = TransactionPaging.hasMore(shown = page.size, total = total),
                isLoadingMore = false,
                pillCounts = FinancePills.counts(accounts, transactions, currentMonth, zone),
                transactionMonthCounts =
                    transactions
                        .groupingBy { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) }
                        .eachCount(),
                loaded = true,
            )
        }

        /** Appends the next page of transactions to the list. */
        fun loadMore() {
            loadingMore.value = true
            txLimit.value = TransactionPaging.nextLimit(txLimit.value)
        }

        /** Loads the full SMS body behind a transaction for the expanded row. */
        suspend fun smsBodyFor(rawSmsId: Long): String? =
            withContext(ioDispatcher) {
                messageLookup.byId(rawSmsId)?.body
            }

        /** Conversation target for the SMS behind [rawSmsId]; null when it was deleted. */
        suspend fun sourceMessageFor(rawSmsId: Long): MessageRef? =
            withContext(ioDispatcher) {
                SourceMessageResolver.resolve(messageLookup.byId(rawSmsId))
            }

        /** Conversation target for the message behind an account's most recent update. */
        suspend fun sourceMessageForAccount(account: AccountEntity): MessageRef? =
            withContext(ioDispatcher) {
                val latest = financeRepository.latestTransactionForAccount(account.accountNumber, account.bankName)
                SourceMessageResolver.resolve(latest?.let { messageLookup.byId(it.rawSmsId) })
            }

        fun setTab(tab: FinanceTab) {
            tabOverride.value = tab
        }

        /** Called only after a successful device-lock authentication. */
        fun revealBalances() = balanceVisibility.reveal()

        /** Re-masks immediately (eye tap while revealed); no auth needed to hide. */
        fun concealBalances() = balanceVisibility.conceal()
    }
