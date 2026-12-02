package com.meamank.pixelsms.ui.finance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.db.AccountEntity
import com.meamank.pixelsms.data.db.TransactionEntity
import com.meamank.pixelsms.domain.model.FinanceTab
import com.meamank.pixelsms.domain.model.TransactionType
import com.meamank.pixelsms.ui.common.RelativeTime
import com.meamank.pixelsms.ui.common.rememberDisplayLocale
import com.meamank.pixelsms.ui.common.rememberRelativeTimeStrings
import com.meamank.pixelsms.ui.components.AmountKind
import com.meamank.pixelsms.ui.components.AmountText
import com.meamank.pixelsms.ui.components.BrandGlyph
import com.meamank.pixelsms.ui.components.EmptyState
import com.meamank.pixelsms.ui.components.MaskedAmountText
import com.meamank.pixelsms.ui.components.SenderAvatar
import com.meamank.pixelsms.ui.components.SwipeDismissSnackbarHost
import com.meamank.pixelsms.ui.navigation.PillConfig
import com.meamank.pixelsms.ui.navigation.ScrollToTop
import com.meamank.pixelsms.ui.theme.LocalSemanticAmountColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TRANSACTION_MONTH_HEADER = DateTimeFormatter.ofPattern("MMMM yyyy")

/**
 * Finance dashboard: the month summary, then one pill-selected section -
 * accounts, credit cards or latest transactions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceScreen(
    onOpenAccount: (accountNumber: String, bank: String) -> Unit,
    onOpenMessage: (threadId: Long, messageId: Long) -> Unit,
    viewModel: FinanceViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val showOlderAccounts by viewModel.showOlderAccounts.collectAsStateWithLifecycle()
    val showOlderCards by viewModel.showOlderCards.collectAsStateWithLifecycle()
    // Hoisted so the title's tap-to-top can drive the list.
    val listState = rememberLazyListState()
    var accountsCollapsed by rememberSaveable { mutableStateOf(false) }
    // Spend Breakdown's inline category list is a disclosure, not a
    // navigation: local screen state keeps it independent of the pills.
    var spendExpanded by rememberSaveable { mutableStateOf(false) }
    // Single-expansion contract shared with the account detail screen: at
    // most one transaction row (across the Transactions and Recharges
    // pills) shows its inline details at a time.
    var expandedTxId by rememberSaveable { mutableStateOf<Long?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val sourceDeletedMessage = stringResource(R.string.source_message_deleted)

    fun openRef(ref: MessageRef?) {
        if (ref != null) {
            onOpenMessage(ref.threadId, ref.messageId)
        } else {
            scope.launch { snackbarHostState.showSnackbar(sourceDeletedMessage) }
        }
    }

    val openTransaction: (TransactionEntity) -> Unit = { tx ->
        scope.launch { openRef(viewModel.sourceMessageFor(tx.rawSmsId)) }
    }
    val openAccountSource: (AccountEntity) -> Unit = { account ->
        scope.launch { openRef(viewModel.sourceMessageForAccount(account)) }
    }

    // ONE screen-level reveal, now the eye inside the Overview hero. The
    // gate is still global: authenticating once reveals every gated figure
    // on the screen.
    val onToggleBalances =
        balanceToggleHandler(
            revealed = state.balancesRevealed,
            onReveal = viewModel::revealBalances,
            onConceal = viewModel::concealBalances,
        )

    Scaffold(
        snackbarHost = { SwipeDismissSnackbarHost(snackbarHostState) },
        topBar = {
            // Same shape as the Messages app bar: a plain top bar with the
            // screen's own name in headline type, not the app name. Tapping
            // the title still jumps back to the top of the list.
            TopAppBar(
                title = { FinanceTitle(onClick = { scope.launch { listState.animateScrollToItem(ScrollToTop.TOP_INDEX) } }) },
            )
        },
    ) { padding ->
        // Issue #63: the state starts on FinanceUiState's defaults - the
        // built-in pill set and order, balances unmasked - until the first
        // settings + data emission sets loaded. Those are not the user's
        // values, so the body stays blank (title bar only) until they are;
        // same gate as the Inbox and Alerts, same reason no spinner.
        if (!state.loaded) return@Scaffold
        val hasAccounts =
            state.bankAccounts.isNotEmpty() ||
                state.staleBankAccounts.isNotEmpty() ||
                state.creditCards.isNotEmpty() ||
                state.staleCreditCards.isNotEmpty()
        if (state.loaded && state.latestTransactions.isEmpty() && !hasAccounts) {
            EmptyState(
                icon = Icons.Outlined.Wallet,
                title = stringResource(R.string.finance_empty_title),
                subtitle = stringResource(R.string.finance_empty_subtitle),
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Pills first, matching the mockup: the Overview dashboard is the
            // content below them, not a card above them.
            if (state.pills.showsRow) {
                item(key = "pills") {
                    FinancePillRow(
                        selected = selectedTab,
                        counts = state.pillCounts,
                        pills = state.pills,
                        onSelect = viewModel::setTab,
                    )
                }
            }
            when (selectedTab) {
                // Every pill hidden, or the Overview pill: the dashboard.
                null,
                FinanceTab.OVERVIEW,
                -> {
                    overviewSection(
                        state = state,
                        spendExpanded = spendExpanded,
                        onToggleSpendDetails = { spendExpanded = !spendExpanded },
                        onToggleBalances = onToggleBalances,
                        onOpenAccount = onOpenAccount,
                        onOpenSource = openAccountSource,
                        onViewAllAccounts = { viewModel.setTab(FinanceTab.ACCOUNTS) },
                        onViewAllCards = { viewModel.setTab(FinanceTab.CREDIT_CARDS) },
                        onViewAllTransactions = { viewModel.setTab(FinanceTab.TRANSACTIONS) },
                        expandedTxId = expandedTxId,
                        onToggleExpanded = { expandedTxId = TransactionExpansion.toggle(expandedTxId, it) },
                        loadSms = viewModel::smsBodyFor,
                        onOpenTransaction = openTransaction,
                    )
                }

                FinanceTab.ACCOUNTS -> {
                    accountsSection(
                        state = state,
                        collapsed = accountsCollapsed,
                        showOlder = showOlderAccounts,
                        onToggleShowOlder = viewModel::toggleShowOlderAccounts,
                        onToggleCollapsed = { accountsCollapsed = !accountsCollapsed },
                        onOpenAccount = onOpenAccount,
                        onOpenSource = openAccountSource,
                    )
                }

                FinanceTab.CREDIT_CARDS -> {
                    creditCardsSection(
                        state = state,
                        showOlder = showOlderCards,
                        onToggleShowOlder = viewModel::toggleShowOlderCards,
                        onOpenAccount = onOpenAccount,
                        onOpenSource = openAccountSource,
                    )
                }

                FinanceTab.TRANSACTIONS -> {
                    transactionsSection(
                        state = state,
                        monthCounts = state.transactionMonthCounts,
                        expandedTxId = expandedTxId,
                        onToggleExpanded = { expandedTxId = TransactionExpansion.toggle(expandedTxId, it) },
                        loadSms = viewModel::smsBodyFor,
                        onOpenTransaction = openTransaction,
                        onLoadMore = viewModel::loadMore,
                    )
                }

                FinanceTab.RECHARGES -> {
                    rechargesSection(
                        state = state,
                        expandedTxId = expandedTxId,
                        onToggleExpanded = { expandedTxId = TransactionExpansion.toggle(expandedTxId, it) },
                        loadSms = viewModel::smsBodyFor,
                        onOpenTransaction = openTransaction,
                    )
                }
            }
        }
    }
}

@Composable
private fun FinanceTitle(onClick: () -> Unit) {
    Text(
        text = stringResource(R.string.finance_title),
        style = MaterialTheme.typography.headlineMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .minimumInteractiveComponentSize()
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = stringResource(R.string.action_scroll_to_top),
                    role = Role.Button,
                    onClick = onClick,
                ),
    )
}

@Composable
private fun FinancePillRow(
    selected: FinanceTab?,
    counts: Map<FinanceTab, Int>,
    pills: PillConfig<FinanceTab>,
    onSelect: (FinanceTab) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(pills.visible, key = { it.name }) { tab ->
            val count = counts[tab] ?: 0
            FilterChip(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                label = { Text(tab.displayName()) },
                trailingIcon =
                    if (count > 0) {
                        { Badge { Text(count.toString()) } }
                    } else {
                        null
                    },
            )
        }
    }
}

@Composable
internal fun FinanceTab.displayName(): String =
    when (this) {
        FinanceTab.OVERVIEW -> stringResource(R.string.finance_overview)
        FinanceTab.ACCOUNTS -> stringResource(R.string.finance_accounts)
        FinanceTab.CREDIT_CARDS -> stringResource(R.string.finance_credit_cards)
        FinanceTab.TRANSACTIONS -> stringResource(R.string.finance_latest_transactions)
        FinanceTab.RECHARGES -> stringResource(R.string.finance_recharges)
    }

private fun LazyListScope.accountsSection(
    state: FinanceUiState,
    collapsed: Boolean,
    showOlder: Boolean,
    onToggleShowOlder: () -> Unit,
    onToggleCollapsed: () -> Unit,
    onOpenAccount: (accountNumber: String, bank: String) -> Unit,
    onOpenSource: (AccountEntity) -> Unit,
) {
    if (state.bankAccounts.isEmpty() && state.staleBankAccounts.isEmpty()) {
        emptySectionItem()
        return
    }
    item(key = "accounts_header") {
        SectionHeader(
            title = stringResource(R.string.finance_accounts),
            collapsed = collapsed,
            onToggle = onToggleCollapsed,
        )
    }
    if (!collapsed) {
        items(state.bankAccounts, key = { "acc_${it.id}" }) { account ->
            BankAccountCard(
                account = account,
                richAvatars = state.showRichAvatars,
                gated = state.balanceGated,
                revealed = state.balancesRevealed,
                onOpen = { onOpenAccount(account.accountNumber, account.bankName) },
                onOpenSource = { onOpenSource(account) },
            )
        }
        if (state.staleBankAccounts.isNotEmpty()) {
            item(key = "accounts_show_older") {
                ShowOlderRow(
                    count = state.staleBankAccounts.size,
                    expanded = showOlder,
                    onToggle = onToggleShowOlder,
                )
            }
            if (showOlder) {
                items(state.staleBankAccounts, key = { "acc_${it.id}" }) { account ->
                    BankAccountCard(
                        account = account,
                        richAvatars = state.showRichAvatars,
                        gated = state.balanceGated,
                        revealed = state.balancesRevealed,
                        onOpen = { onOpenAccount(account.accountNumber, account.bankName) },
                        onOpenSource = { onOpenSource(account) },
                    )
                }
            }
        }
    }
}

/**
 * One bank account / wallet row - shared by the active and older lists.
 *
 * Layout contract: the trailing amount measures FIRST at its natural width
 * (never squeezed), the name column takes the remaining width and wraps to
 * at most [FinanceRowLayout.MAX_NAME_LINES] lines before ellipsizing. The
 * per-row eye and open-in-new buttons are gone: revealing is screen-level
 * (top-bar eye) and the whole card opens the account detail - the source
 * message stays reachable via long-press and from the detail screen's rows.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BankAccountCard(
    account: AccountEntity,
    richAvatars: Boolean,
    gated: Boolean,
    revealed: Boolean,
    onOpen: () -> Unit,
    onOpenSource: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .combinedClickable(
                        onClickLabel = stringResource(R.string.finance_open_account_detail),
                        onLongClickLabel = stringResource(R.string.finance_open_source_sms),
                        onClick = onOpen,
                        onLongClick = onOpenSource,
                    ).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SenderAvatar(
                name = account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                richAvatars = richAvatars,
                isKnownSender = account.bankName.isNotBlank(),
                glyph = accountGlyph(account.type),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = FinanceRowLayout.MAX_NAME_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        listOfNotNull(
                            maskedAccountLabel(account.accountNumber),
                            stringResource(
                                R.string.finance_updated,
                                RelativeTime.format(account.lastUpdated, rememberRelativeTimeStrings()),
                            ),
                        ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            account.lastKnownBalance?.let { balance ->
                MaskedAmountText(
                    amount = balance,
                    currency = account.currency,
                    kind = AmountKind.BALANCE,
                    gated = gated,
                    revealed = revealed,
                )
            } ?: Text(
                text = "-",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * Disclosure row for accounts/cards with no update in over a year
 * ([StaleAccounts.STALE_AFTER]). Collapsed by default; expansion is
 * session-only.
 */
@Composable
private fun ShowOlderRow(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text =
                if (expanded) {
                    stringResource(R.string.finance_hide_older)
                } else {
                    stringResource(R.string.finance_show_older, count)
                },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun LazyListScope.creditCardsSection(
    state: FinanceUiState,
    showOlder: Boolean,
    onToggleShowOlder: () -> Unit,
    onOpenAccount: (accountNumber: String, bank: String) -> Unit,
    onOpenSource: (AccountEntity) -> Unit,
) {
    if (state.creditCards.isEmpty() && state.staleCreditCards.isEmpty()) {
        emptySectionItem()
        return
    }
    if (state.cardsAboveSafeLimit > 0) {
        item(key = "cards_alert") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = stringResource(R.string.finance_high_usage_alert, state.cardsAboveSafeLimit),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    items(state.creditCards, key = { "card_${it.account.id}" }) { card ->
        CreditCardCard(
            card = card,
            richAvatars = state.showRichAvatars,
            gated = state.balanceGated,
            revealed = state.balancesRevealed,
            onOpen = { onOpenAccount(card.account.accountNumber, card.account.bankName) },
            onOpenSource = { onOpenSource(card.account) },
        )
    }
    if (state.staleCreditCards.isNotEmpty()) {
        item(key = "cards_show_older") {
            ShowOlderRow(
                count = state.staleCreditCards.size,
                expanded = showOlder,
                onToggle = onToggleShowOlder,
            )
        }
        if (showOlder) {
            items(state.staleCreditCards, key = { "card_${it.account.id}" }) { card ->
                CreditCardCard(
                    card = card,
                    richAvatars = state.showRichAvatars,
                    gated = state.balanceGated,
                    revealed = state.balancesRevealed,
                    onOpen = { onOpenAccount(card.account.accountNumber, card.account.bankName) },
                    onOpenSource = { onOpenSource(card.account) },
                )
            }
        }
    }
}

private fun LazyListScope.transactionsSection(
    state: FinanceUiState,
    monthCounts: Map<YearMonth, Int>,
    expandedTxId: Long?,
    onToggleExpanded: (Long) -> Unit,
    loadSms: suspend (rawSmsId: Long) -> String?,
    onOpenTransaction: (TransactionEntity) -> Unit,
    onLoadMore: () -> Unit,
) {
    if (state.latestTransactions.isEmpty()) {
        emptySectionItem()
        return
    }
    transactionMonthGroups(state.latestTransactions, ZoneId.systemDefault()).forEach { group ->
        item(key = "tx_month_${group.month}") {
            TransactionMonthHeader(
                month = group.month,
                count = monthCounts[group.month] ?: group.transactions.size,
            )
        }
        item(key = "tx_group_${group.month}") {
            FinanceGroup {
                group.transactions.forEachIndexed { index, tx ->
                    TransactionCard(
                        tx = tx,
                        showRichAvatars = state.showRichAvatars,
                        expanded = expandedTxId == tx.id,
                        onToggleExpanded = { onToggleExpanded(tx.id) },
                        loadSms = { loadSms(tx.rawSmsId) },
                        balanceGated = state.balanceGated,
                        balancesRevealed = state.balancesRevealed,
                        onOpenTransaction = onOpenTransaction,
                    )
                    if (index < group.transactions.lastIndex) FinanceGroupDivider()
                }
            }
        }
    }
    item(key = "tx_load_more") {
        LoadMoreRow(
            hasMore = state.hasMoreTransactions,
            loading = state.isLoadingMore,
            onLoadMore = onLoadMore,
        )
    }
}

private data class TransactionMonthGroup(
    val month: YearMonth,
    val transactions: List<TransactionEntity>,
)

private fun transactionMonthGroups(
    transactions: List<TransactionEntity>,
    zone: ZoneId,
): List<TransactionMonthGroup> =
    transactions
        .groupBy { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) }
        .map { (month, items) -> TransactionMonthGroup(month, items) }
        .sortedByDescending { it.month }

@Composable
private fun TransactionMonthHeader(
    month: YearMonth,
    count: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = TRANSACTION_MONTH_HEADER.withLocale(rememberDisplayLocale()).format(month.atDay(1)),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = pluralStringResource(R.plurals.finance_month_count, count, count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Prepaid recharges only - the same grouped rows as the transactions pill. */
private fun LazyListScope.rechargesSection(
    state: FinanceUiState,
    expandedTxId: Long?,
    onToggleExpanded: (Long) -> Unit,
    loadSms: suspend (rawSmsId: Long) -> String?,
    onOpenTransaction: (TransactionEntity) -> Unit,
) {
    if (state.rechargeTransactions.isEmpty()) {
        emptySectionItem()
        return
    }
    item(key = "rc_group") {
        FinanceGroup {
            state.rechargeTransactions.forEachIndexed { index, tx ->
                TransactionCard(
                    tx = tx,
                    showRichAvatars = state.showRichAvatars,
                    expanded = expandedTxId == tx.id,
                    onToggleExpanded = { onToggleExpanded(tx.id) },
                    loadSms = { loadSms(tx.rawSmsId) },
                    balanceGated = state.balanceGated,
                    balancesRevealed = state.balancesRevealed,
                    onOpenTransaction = onOpenTransaction,
                )
                if (index < state.rechargeTransactions.lastIndex) FinanceGroupDivider()
            }
        }
    }
}

/**
 * One row inside a Transactions/Recharges group. The group supplies the
 * Settings-style 28dp surface; the row stays transparent and is separated by
 * an inset divider. Amounts stay neutral, and the debit/credit meaning lives
 * in a semantic pill. Tapping expands the shared inline details
 * ([TransactionExpansionDetails]) inside the same row.
 */
@Composable
private fun TransactionCard(
    tx: TransactionEntity,
    showRichAvatars: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    loadSms: suspend () -> String?,
    balanceGated: Boolean,
    balancesRevealed: Boolean,
    onOpenTransaction: (TransactionEntity) -> Unit,
) {
    val credit = tx.type == TransactionType.CREDIT
    val amountColors = LocalSemanticAmountColors.current
    val badgeColor = if (credit) amountColors.credit else amountColors.debit
    val relativeTime = RelativeTime.format(tx.timestamp, rememberRelativeTimeStrings())
    val bank = tx.bankName.takeIf { it.isNotBlank() }
    val title = tx.merchantName ?: bank ?: stringResource(R.string.finance_transaction)
    val account =
        tx.accountNumber
            ?.takeIf { it.isNotBlank() }
            ?.let { stringResource(R.string.finance_masked_account, it) }
    val subtitle =
        listOfNotNull(bank.takeIf { it != title }, account)
            .joinToString(" · ")
            .ifBlank { stringResource(R.string.finance_transaction) }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel =
                        stringResource(
                            if (expanded) R.string.finance_collapse_section else R.string.finance_expand_section,
                        ),
                    onClick = onToggleExpanded,
                ).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SenderAvatar(
                    name = financeTransactionAvatarName(tx.merchantName, tx.bankName),
                    richAvatars = showRichAvatars,
                    isKnownSender = tx.bankName.isNotBlank(),
                    glyph = BrandGlyph.BANK,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    AmountText(
                        amount = tx.amount,
                        currency = tx.currency,
                        type = tx.type,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = relativeTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Surface(shape = CircleShape, color = badgeColor.copy(alpha = 0.16f)) {
                            Text(
                                text = stringResource(if (credit) R.string.finance_credit else R.string.finance_debit),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.padding(top = 8.dp)) {
                TransactionExpansionDetails(
                    tx = tx,
                    loadSms = loadSms,
                    balanceGated = balanceGated,
                    balancesRevealed = balancesRevealed,
                    onOpenMessage = { onOpenTransaction(tx) },
                )
            }
        }
    }
}

/** "Load more" control, replaced by a subtle terminator once everything is loaded. */
@Composable
fun LoadMoreRow(
    hasMore: Boolean,
    loading: Boolean,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        if (hasMore) {
            val description = stringResource(R.string.finance_load_more_desc)
            OutlinedButton(
                onClick = onLoadMore,
                enabled = !loading,
                modifier = Modifier.semantics { contentDescription = description },
            ) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.finance_loading_more))
                } else {
                    Text(stringResource(R.string.finance_load_more))
                }
            }
        } else {
            Text(
                text = stringResource(R.string.finance_all_loaded),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun LazyListScope.emptySectionItem() {
    item(key = "section_empty") {
        Text(
            text = stringResource(R.string.finance_section_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 24.dp),
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    collapsed: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onToggle) {
            Icon(
                imageVector = if (collapsed) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                contentDescription =
                    if (collapsed) {
                        stringResource(R.string.finance_expand_section)
                    } else {
                        stringResource(R.string.finance_collapse_section)
                    },
            )
        }
    }
}

/**
 * One credit card. The headline figure is the issuer-reported AVAILABLE
 * LIMIT (see [CreditCardFigures.headline]) - never a fabricated ₹0 balance.
 * When both the total limit and the available limit are known, outstanding
 * (total − available) is shown as a secondary line and drives the
 * utilization bar. Tap opens the account detail; long-press opens the
 * source message (the open-source button was removed with the per-row eye).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CreditCardCard(
    card: CreditCardItem,
    richAvatars: Boolean,
    gated: Boolean,
    revealed: Boolean,
    onOpen: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val figures = card.figures
    val barColor =
        when (figures.level) {
            UtilizationLevel.NORMAL -> MaterialTheme.colorScheme.primary
            UtilizationLevel.WARNING -> MaterialTheme.colorScheme.tertiary
            UtilizationLevel.DANGER -> MaterialTheme.colorScheme.error
        }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClickLabel = stringResource(R.string.finance_open_account_detail),
                    onLongClickLabel = stringResource(R.string.finance_open_source_sms),
                    onClick = onOpen,
                    onLongClick = onOpenSource,
                ).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SenderAvatar(
                    name = card.account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                    richAvatars = richAvatars,
                    isKnownSender = card.account.bankName.isNotBlank(),
                    glyph = accountGlyph(card.account.type),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = card.account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = FinanceRowLayout.MAX_NAME_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )
                    maskedAccountLabel(card.account.accountNumber)?.let { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    when (val headline = CreditCardFigures.headline(figures)) {
                        is CardHeadline.AvailableLimit -> {
                            Text(
                                text = stringResource(R.string.finance_available_limit),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            MaskedAmountText(
                                amount = headline.amount,
                                currency = card.account.currency,
                                kind = AmountKind.BALANCE,
                                gated = gated,
                                revealed = revealed,
                            )
                        }

                        is CardHeadline.Outstanding -> {
                            Text(
                                text = stringResource(R.string.finance_outstanding),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            MaskedAmountText(
                                amount = headline.amount,
                                currency = card.account.currency,
                                kind = AmountKind.BALANCE,
                                gated = gated,
                                revealed = revealed,
                            )
                        }

                        CardHeadline.NoData -> {
                            Text(
                                text = stringResource(R.string.finance_no_limit_data),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            // Outstanding = total − available, only when derivable AND not
            // already the headline (i.e. the available limit is known).
            if (figures.availableLimit != null && figures.outstanding != null) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.finance_outstanding),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    MaskedAmountText(
                        amount = figures.outstanding,
                        currency = card.account.currency,
                        kind = AmountKind.BALANCE,
                        gated = gated,
                        revealed = revealed,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            AnimatedVisibility(visible = figures.utilization != null) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { figures.utilization ?: 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = barColor,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text =
                            stringResource(
                                R.string.finance_utilization,
                                ((figures.utilization ?: 0f) * 100).toInt(),
                            ),
                        style = MaterialTheme.typography.labelMedium,
                        color = barColor,
                    )
                }
            }
        }
    }
}
