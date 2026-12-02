package com.meamank.pixelsms.ui.finance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import com.meamank.pixelsms.data.db.AccountEntity
import com.meamank.pixelsms.data.db.TransactionEntity
import com.meamank.pixelsms.domain.model.AccountType
import com.meamank.pixelsms.domain.model.FinanceView
import com.meamank.pixelsms.domain.model.MerchantCategory
import com.meamank.pixelsms.domain.model.MoneyFormat
import com.meamank.pixelsms.domain.model.TransactionType
import com.meamank.pixelsms.ui.common.RelativeTime
import com.meamank.pixelsms.ui.common.rememberRelativeTimeStrings
import com.meamank.pixelsms.ui.components.AmountText
import com.meamank.pixelsms.ui.components.AvatarDefaults
import com.meamank.pixelsms.ui.components.BalanceMask
import com.meamank.pixelsms.ui.components.SenderAvatar
import com.meamank.pixelsms.ui.components.TooltipIconButton
import com.meamank.pixelsms.ui.theme.LocalSemanticAmountColors
import kotlin.math.roundToInt

/** How many recent transactions the Overview lists before "View all". */
private const val OVERVIEW_RECENT_LIMIT = 4

// The hero is a fixed dark surface in BOTH themes: its content colors are
// therefore fixed too, chosen for contrast against the navy → teal gradient.
// Semantic amount colors stay red/green - only pale enough to read on dark.
private val HeroStart = Color(0xFF15233B)
private val HeroEnd = Color(0xFF0C4650)
private val HeroContent = Color(0xFFFFFFFF)
private val HeroMuted = Color(0xFFC3CDDC)
private val HeroSpent = Color(0xFFFF9A90)
private val HeroIncome = Color(0xFF86E7A2)

/**
 * Fixed colors for the Spend Breakdown bar. Like the semantic amount colors,
 * these deliberately bypass the wallpaper-derived colorScheme: the same
 * category must keep the same color on every device, and the white
 * percentage text is checked for contrast against all five.
 */
private val SpendSegmentColors =
    listOf(
        Color(0xFF2563EB),
        Color(0xFF0F766E),
        Color(0xFFC2410C),
        Color(0xFF7E22CE),
        Color(0xFF4B5563),
    )

/**
 * The Overview dashboard, in the mockup's order: balance hero, the accounts
 * and credit-card carousels, the spend breakdown, then recent SMS
 * transactions. Empty sections are omitted rather than rendered blank.
 */
fun LazyListScope.overviewSection(
    state: FinanceUiState,
    spendExpanded: Boolean,
    onToggleSpendDetails: () -> Unit,
    onToggleBalances: () -> Unit,
    onOpenAccount: (accountNumber: String, bank: String) -> Unit,
    onOpenSource: (AccountEntity) -> Unit,
    onViewAllAccounts: () -> Unit,
    onViewAllCards: () -> Unit,
    onViewAllTransactions: () -> Unit,
    expandedTxId: Long?,
    onToggleExpanded: (Long) -> Unit,
    loadSms: suspend (rawSmsId: Long) -> String?,
    onOpenTransaction: (TransactionEntity) -> Unit,
) {
    item(key = "overview_hero") {
        OverviewHero(
            totalBalance = state.totalBalance,
            totalBalanceCurrency = state.totalBalanceCurrency,
            otherCurrencyCount = state.totalBalanceOtherCurrencyCount,
            spent = state.monthDebits,
            income = state.monthCredits,
            monthCurrency = state.monthCurrency,
            lastUpdatedMs = state.lastUpdatedMs,
            gated = state.balanceGated,
            revealed = state.balancesRevealed,
            onToggleBalances = onToggleBalances,
        )
    }
    if (state.bankAccounts.isNotEmpty()) {
        item(key = "overview_accounts") {
            AccountCarousel(
                accounts = state.bankAccounts,
                listView = state.financeView == FinanceView.LIST,
                richAvatars = state.showRichAvatars,
                gated = state.balanceGated,
                revealed = state.balancesRevealed,
                onOpenAccount = onOpenAccount,
                onOpenSource = onOpenSource,
                onViewAll = onViewAllAccounts,
            )
        }
    }
    if (state.creditCards.isNotEmpty()) {
        item(key = "overview_cards") {
            CreditCardCarousel(
                cards = state.creditCards,
                listView = state.financeView == FinanceView.LIST,
                richAvatars = state.showRichAvatars,
                gated = state.balanceGated,
                revealed = state.balancesRevealed,
                onOpenAccount = onOpenAccount,
                onOpenSource = onOpenSource,
                onViewAll = onViewAllCards,
            )
        }
    }
    if (state.categorySpending.isNotEmpty()) {
        item(key = "overview_spend") {
            SpendBreakdownCard(
                categories = state.categorySpending,
                expanded = spendExpanded,
                onToggle = onToggleSpendDetails,
                gated = state.balanceGated,
                revealed = state.balancesRevealed,
            )
        }
    }
    if (state.latestTransactions.isNotEmpty()) {
        item(key = "overview_recent") {
            RecentTransactionsCard(
                transactions = state.latestTransactions.take(OVERVIEW_RECENT_LIMIT),
                richAvatars = state.showRichAvatars,
                expandedTxId = expandedTxId,
                onToggleExpanded = onToggleExpanded,
                loadSms = loadSms,
                balanceGated = state.balanceGated,
                balancesRevealed = state.balancesRevealed,
                onOpenTransaction = onOpenTransaction,
                onViewAll = onViewAllTransactions,
            )
        }
    }
}

/* ------------------------------------------------------------------------- */
/* Balance hero                                                              */
/* ------------------------------------------------------------------------- */

@Composable
private fun OverviewHero(
    totalBalance: Double?,
    totalBalanceCurrency: String,
    otherCurrencyCount: Int,
    spent: Double,
    income: Double,
    monthCurrency: String,
    lastUpdatedMs: Long?,
    gated: Boolean,
    revealed: Boolean,
    onToggleBalances: () -> Unit,
) {
    val masked = BalanceMask.isMasked(gated, revealed)
    val hiddenDescription = stringResource(R.string.balance_hidden)
    val balanceText =
        when {
            totalBalance == null -> stringResource(R.string.finance_no_balance)
            masked -> BalanceMask.mask(totalBalanceCurrency)
            else -> MoneyFormat.format(totalBalance, totalBalanceCurrency)
        }
    val spentText = if (masked) BalanceMask.mask(monthCurrency) else MoneyFormat.format(spent, monthCurrency)
    val incomeText = if (masked) BalanceMask.mask(monthCurrency) else MoneyFormat.format(income, monthCurrency)
    val updatedText =
        lastUpdatedMs?.let {
            stringResource(R.string.finance_updated_from_sms, RelativeTime.format(it, rememberRelativeTimeStrings()))
        } ?: stringResource(R.string.finance_overview_source)

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Brush.linearGradient(listOf(HeroStart, HeroEnd))),
    ) {
        Column(Modifier.fillMaxWidth().padding(24.dp)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.finance_overview_balance),
                        style = MaterialTheme.typography.labelMedium,
                        color = HeroMuted,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = balanceText,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (totalBalance == null && !masked) HeroMuted else HeroContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (masked) Modifier.clearAndSetSemantics { contentDescription = hiddenDescription } else Modifier,
                        )
                        if (gated) {
                            TooltipIconButton(
                                label =
                                    stringResource(
                                        if (revealed) R.string.balance_hide_balances else R.string.balance_show_balances,
                                    ),
                                onClick = onToggleBalances,
                                icon = if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                tint = HeroContent,
                            )
                        }
                    }
                    if (otherCurrencyCount > 0) {
                        Text(
                            text =
                                pluralStringResource(
                                    R.plurals.finance_overview_other_currency,
                                    otherCurrencyCount,
                                    otherCurrencyCount,
                                ),
                            style = MaterialTheme.typography.labelSmall,
                            color = HeroMuted,
                        )
                    }
                }
                VerticalDivider(
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 16.dp),
                    color = HeroContent.copy(alpha = 0.16f),
                )
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(min = 112.dp)) {
                    HeroMetric(
                        label = stringResource(R.string.finance_overview_spent),
                        value = spentText,
                        color = HeroSpent,
                        masked = masked,
                        hiddenDescription = hiddenDescription,
                    )
                    Spacer(Modifier.height(12.dp))
                    HeroMetric(
                        label = stringResource(R.string.finance_overview_income),
                        value = incomeText,
                        color = HeroIncome,
                        masked = masked,
                        hiddenDescription = hiddenDescription,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = HeroContent.copy(alpha = 0.14f))
            Spacer(Modifier.height(12.dp))
            Text(
                text = updatedText,
                style = MaterialTheme.typography.labelSmall,
                color = HeroMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeroMetric(
    label: String,
    value: String,
    color: Color,
    masked: Boolean,
    hiddenDescription: String,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = HeroMuted,
    )
    Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (masked) Modifier.clearAndSetSemantics { contentDescription = hiddenDescription } else Modifier,
    )
}

/* ------------------------------------------------------------------------- */
/* Accounts + credit cards carousels                                         */
/* ------------------------------------------------------------------------- */

/** One container/content pair for a carousel card, cycled across the row. */
private data class CarouselPalette(
    val container: Color,
    val content: Color,
)

@Composable
private fun carouselPalette(index: Int): CarouselPalette {
    val scheme = MaterialTheme.colorScheme
    return when (index % 3) {
        0 -> CarouselPalette(scheme.primaryContainer, scheme.onPrimaryContainer)
        1 -> CarouselPalette(scheme.secondaryContainer, scheme.onSecondaryContainer)
        else -> CarouselPalette(scheme.tertiaryContainer, scheme.onTertiaryContainer)
    }
}

@Composable
private fun AccountCarousel(
    accounts: List<AccountEntity>,
    listView: Boolean,
    richAvatars: Boolean,
    gated: Boolean,
    revealed: Boolean,
    onOpenAccount: (accountNumber: String, bank: String) -> Unit,
    onOpenSource: (AccountEntity) -> Unit,
    onViewAll: () -> Unit,
) {
    Column {
        OverviewSectionHeader(
            title = stringResource(R.string.finance_overview_accounts_title, accounts.size),
            onViewAll = onViewAll,
        )
        if (listView) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column {
                    accounts.forEachIndexed { index, account ->
                        AccountOverviewListRow(
                            account = account,
                            richAvatars = richAvatars,
                            gated = gated,
                            revealed = revealed,
                            onOpen = { onOpenAccount(account.accountNumber, account.bankName) },
                            onOpenSource = { onOpenSource(account) },
                        )
                        if (index < accounts.lastIndex) {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
            ) {
                itemsIndexed(accounts, key = { _, account -> "overview_acc_${account.id}" }) { index, account ->
                    AccountCarouselCard(
                        account = account,
                        palette = carouselPalette(index),
                        richAvatars = richAvatars,
                        gated = gated,
                        revealed = revealed,
                        onOpen = { onOpenAccount(account.accountNumber, account.bankName) },
                        onOpenSource = { onOpenSource(account) },
                    )
                }
            }
        }
    }
}

/** Compact list-mode row for the Overview accounts section. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountOverviewListRow(
    account: AccountEntity,
    richAvatars: Boolean,
    gated: Boolean,
    revealed: Boolean,
    onOpen: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val masked = BalanceMask.isMasked(gated, revealed)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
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
            size = AvatarDefaults.compactSize,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    listOfNotNull(
                        maskedAccountLabel(account.accountNumber),
                        accountTypeLabel(account.type),
                    ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        OverviewListAmount(
            amount = account.lastKnownBalance,
            currency = account.currency,
            masked = masked,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountCarouselCard(
    account: AccountEntity,
    palette: CarouselPalette,
    richAvatars: Boolean,
    gated: Boolean,
    revealed: Boolean,
    onOpen: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val masked = BalanceMask.isMasked(gated, revealed)
    val hiddenDescription = stringResource(R.string.balance_hidden)
    Card(
        modifier =
            Modifier
                .width(236.dp)
                .combinedClickable(
                    onClickLabel = stringResource(R.string.finance_open_account_detail),
                    onLongClickLabel = stringResource(R.string.finance_open_source_sms),
                    onClick = onOpen,
                    onLongClick = onOpenSource,
                ),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = palette.container, contentColor = palette.content),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 164.dp).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SenderAvatar(
                    name = account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                    richAvatars = richAvatars,
                    isKnownSender = account.bankName.isNotBlank(),
                    glyph = accountGlyph(account.type),
                    size = AvatarDefaults.compactSize,
                )
                Spacer(Modifier.weight(1f))
                CarouselTypePill(label = accountTypeLabel(account.type), content = palette.content)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                style = MaterialTheme.typography.titleMedium,
                color = palette.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            maskedAccountLabel(account.accountNumber)?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.content.copy(alpha = 0.8f),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.finance_balance),
                style = MaterialTheme.typography.labelSmall,
                color = palette.content.copy(alpha = 0.75f),
            )
            Text(
                text =
                    when {
                        account.lastKnownBalance == null -> stringResource(R.string.finance_no_balance)
                        masked -> BalanceMask.mask(account.currency)
                        else -> MoneyFormat.format(account.lastKnownBalance, account.currency)
                    },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = palette.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    if (masked) {
                        Modifier.clearAndSetSemantics { contentDescription = hiddenDescription }
                    } else {
                        Modifier
                    },
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text =
                    stringResource(
                        R.string.finance_updated_from_sms,
                        RelativeTime.format(account.lastUpdated, rememberRelativeTimeStrings()),
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = palette.content.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CreditCardCarousel(
    cards: List<CreditCardItem>,
    listView: Boolean,
    richAvatars: Boolean,
    gated: Boolean,
    revealed: Boolean,
    onOpenAccount: (accountNumber: String, bank: String) -> Unit,
    onOpenSource: (AccountEntity) -> Unit,
    onViewAll: () -> Unit,
) {
    Column {
        OverviewSectionHeader(
            title = stringResource(R.string.finance_overview_cards_title, cards.size),
            onViewAll = onViewAll,
        )
        if (listView) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column {
                    cards.forEachIndexed { index, card ->
                        CreditCardOverviewListRow(
                            card = card,
                            richAvatars = richAvatars,
                            gated = gated,
                            revealed = revealed,
                            onOpen = { onOpenAccount(card.account.accountNumber, card.account.bankName) },
                            onOpenSource = { onOpenSource(card.account) },
                        )
                        if (index < cards.lastIndex) {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
            ) {
                itemsIndexed(cards, key = { _, card -> "overview_card_${card.account.id}" }) { index, card ->
                    CreditCardCarouselCard(
                        card = card,
                        palette = carouselPalette(index + 1),
                        richAvatars = richAvatars,
                        gated = gated,
                        revealed = revealed,
                        onOpen = { onOpenAccount(card.account.accountNumber, card.account.bankName) },
                        onOpenSource = { onOpenSource(card.account) },
                    )
                }
            }
        }
    }
}

/** Compact list-mode row for the Overview credit-card section. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CreditCardOverviewListRow(
    card: CreditCardItem,
    richAvatars: Boolean,
    gated: Boolean,
    revealed: Boolean,
    onOpen: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val masked = BalanceMask.isMasked(gated, revealed)
    val figures = card.figures
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClickLabel = stringResource(R.string.finance_open_account_detail),
                    onLongClickLabel = stringResource(R.string.finance_open_source_sms),
                    onClick = onOpen,
                    onLongClick = onOpenSource,
                ).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SenderAvatar(
            name = card.account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
            richAvatars = richAvatars,
            isKnownSender = card.account.bankName.isNotBlank(),
            glyph = accountGlyph(card.account.type),
            size = AvatarDefaults.compactSize,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = card.account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    listOfNotNull(
                        maskedAccountLabel(card.account.accountNumber),
                        figures.utilization?.let {
                            stringResource(R.string.finance_utilization, (it * 100).roundToInt())
                        },
                    ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
                    OverviewListAmount(
                        amount = headline.amount,
                        currency = card.account.currency,
                        masked = masked,
                    )
                }

                is CardHeadline.Outstanding -> {
                    Text(
                        text = stringResource(R.string.finance_outstanding),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OverviewListAmount(
                        amount = headline.amount,
                        currency = card.account.currency,
                        masked = masked,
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
}

@Composable
private fun OverviewListAmount(
    amount: Double?,
    currency: String,
    masked: Boolean,
) {
    val hiddenDescription = stringResource(R.string.balance_hidden)
    Text(
        text =
            when {
                amount == null -> "-"
                masked -> BalanceMask.mask(currency)
                else -> MoneyFormat.format(amount, currency)
            },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            if (masked && amount != null) {
                Modifier.clearAndSetSemantics { contentDescription = hiddenDescription }
            } else {
                Modifier
            },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CreditCardCarouselCard(
    card: CreditCardItem,
    palette: CarouselPalette,
    richAvatars: Boolean,
    gated: Boolean,
    revealed: Boolean,
    onOpen: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val masked = BalanceMask.isMasked(gated, revealed)
    val figures = card.figures
    Card(
        modifier =
            Modifier
                .width(236.dp)
                .combinedClickable(
                    onClickLabel = stringResource(R.string.finance_open_account_detail),
                    onLongClickLabel = stringResource(R.string.finance_open_source_sms),
                    onClick = onOpen,
                    onLongClick = onOpenSource,
                ),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = palette.container, contentColor = palette.content),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 164.dp).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SenderAvatar(
                    name = card.account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                    richAvatars = richAvatars,
                    isKnownSender = card.account.bankName.isNotBlank(),
                    glyph = accountGlyph(card.account.type),
                    size = AvatarDefaults.compactSize,
                )
                Spacer(Modifier.weight(1f))
                CarouselTypePill(label = stringResource(R.string.finance_card), content = palette.content)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = card.account.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                style = MaterialTheme.typography.titleMedium,
                color = palette.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            maskedAccountLabel(card.account.accountNumber)?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.content.copy(alpha = 0.8f),
                )
            }
            Spacer(Modifier.weight(1f))
            when (val headline = CreditCardFigures.headline(figures)) {
                is CardHeadline.AvailableLimit -> {
                    Text(
                        text = stringResource(R.string.finance_available_limit),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.content.copy(alpha = 0.75f),
                    )
                    HeadlineAmount(
                        amount = headline.amount,
                        currency = card.account.currency,
                        palette = palette,
                        masked = masked,
                    )
                }

                is CardHeadline.Outstanding -> {
                    Text(
                        text = stringResource(R.string.finance_outstanding),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.content.copy(alpha = 0.75f),
                    )
                    HeadlineAmount(
                        amount = headline.amount,
                        currency = card.account.currency,
                        palette = palette,
                        masked = masked,
                    )
                }

                CardHeadline.NoData -> {
                    Text(
                        text = stringResource(R.string.finance_no_limit_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.content.copy(alpha = 0.85f),
                    )
                }
            }
            figures.utilization?.let { utilization ->
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { utilization },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = palette.content,
                    trackColor = palette.content.copy(alpha = 0.22f),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.finance_utilization, (utilization * 100).roundToInt()),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.content.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun HeadlineAmount(
    amount: Double,
    currency: String,
    palette: CarouselPalette,
    masked: Boolean,
) {
    val hiddenDescription = stringResource(R.string.balance_hidden)
    Text(
        text = if (masked) BalanceMask.mask(currency) else MoneyFormat.format(amount, currency),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        color = palette.content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            if (masked) {
                Modifier.clearAndSetSemantics { contentDescription = hiddenDescription }
            } else {
                Modifier
            },
    )
}

@Composable
private fun CarouselTypePill(
    label: String,
    content: Color,
) {
    Surface(shape = CircleShape, color = content.copy(alpha = 0.14f)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun accountTypeLabel(type: AccountType): String =
    when (type) {
        AccountType.SAVINGS -> stringResource(R.string.finance_savings)
        AccountType.WALLET -> stringResource(R.string.finance_wallet)
        AccountType.CREDIT_CARD -> stringResource(R.string.finance_card)
    }

/* ------------------------------------------------------------------------- */
/* Spend breakdown                                                           */
/* ------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpendBreakdownCard(
    categories: List<CategorySpend>,
    expanded: Boolean,
    onToggle: () -> Unit,
    gated: Boolean,
    revealed: Boolean,
) {
    val masked = BalanceMask.isMasked(gated, revealed)
    val total = categories.sumOf { it.amount }
    val segments = remember(categories) { SpendingBreakdown.barSegments(categories) }
    val segmentDescriptions = ArrayList<String>(segments.size)
    for (segment in segments) {
        segmentDescriptions.add("${segment.category.displayName()} ${percentage(segment.amount, total)}%")
    }
    val barDescription =
        stringResource(
            R.string.finance_spend_bar_description,
            segmentDescriptions.joinToString(", "),
        )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.finance_spend_breakdown),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onToggle, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(
                        text = stringResource(if (expanded) R.string.finance_hide_details else R.string.finance_details),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .semantics { contentDescription = barDescription },
            ) {
                segments.forEachIndexed { index, segment ->
                    Box(
                        modifier =
                            Modifier
                                .weight(segment.amount.toFloat())
                                .fillMaxHeight()
                                .background(SpendSegmentColors[index % SpendSegmentColors.size]),
                        contentAlignment = Alignment.Center,
                    ) {
                        val percent = percentage(segment.amount, total)
                        if (percent >= 6) {
                            Text(
                                text = stringResource(R.string.finance_share_percent, percent),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                segments.forEachIndexed { index, segment ->
                    SpendLegendChip(
                        segment = segment,
                        color = SpendSegmentColors[index % SpendSegmentColors.size],
                        masked = masked,
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    categories.forEachIndexed { index, spend ->
                        SpendDetailRow(
                            spend = spend,
                            total = total,
                            masked = masked,
                            color = SpendSegmentColors[index % SpendSegmentColors.size],
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpendLegendChip(
    segment: CategorySpend,
    color: Color,
    masked: Boolean,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(
                text = segment.category.displayName(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (masked) BalanceMask.mask(segment.currency) else MoneyFormat.format(segment.amount, segment.currency),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SpendDetailRow(
    spend: CategorySpend,
    total: Double,
    masked: Boolean,
    color: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = spend.category.displayName(),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.finance_share_percent, percentage(spend.amount, total)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = if (masked) BalanceMask.mask(spend.currency) else MoneyFormat.format(spend.amount, spend.currency),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun percentage(
    amount: Double,
    total: Double,
): Int = if (total <= 0.0) 0 else (amount / total * 100).roundToInt()

/* ------------------------------------------------------------------------- */
/* Recent transactions                                                       */
/* ------------------------------------------------------------------------- */

@Composable
private fun RecentTransactionsCard(
    transactions: List<TransactionEntity>,
    richAvatars: Boolean,
    expandedTxId: Long?,
    onToggleExpanded: (Long) -> Unit,
    loadSms: suspend (rawSmsId: Long) -> String?,
    balanceGated: Boolean,
    balancesRevealed: Boolean,
    onOpenTransaction: (TransactionEntity) -> Unit,
    onViewAll: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.finance_recent_transactions),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onViewAll, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(text = stringResource(R.string.finance_view_all), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            transactions.forEachIndexed { index, tx ->
                RecentTransactionRow(
                    tx = tx,
                    richAvatars = richAvatars,
                    expanded = expandedTxId == tx.id,
                    onToggleExpanded = { onToggleExpanded(tx.id) },
                    loadSms = { loadSms(tx.rawSmsId) },
                    balanceGated = balanceGated,
                    balancesRevealed = balancesRevealed,
                    onOpenTransaction = onOpenTransaction,
                    showDivider = index != transactions.lastIndex,
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun RecentTransactionRow(
    tx: TransactionEntity,
    richAvatars: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    loadSms: suspend () -> String?,
    balanceGated: Boolean,
    balancesRevealed: Boolean,
    onOpenTransaction: (TransactionEntity) -> Unit,
    showDivider: Boolean,
) {
    val context = LocalContext.current
    val timestamp =
        remember(tx.timestamp, context) {
            AppDateTimeFormatter.formatDate(context, tx.timestamp, includeYear = false) +
                ", " +
                AppDateTimeFormatter.formatTime(context, tx.timestamp)
        }
    val credit = tx.type == TransactionType.CREDIT
    val amountColors = LocalSemanticAmountColors.current
    val badgeColor = if (credit) amountColors.credit else amountColors.debit
    val detail =
        listOfNotNull(tx.merchantName?.takeIf { it.isNotBlank() })
            .joinToString(" · ")
            .ifBlank { stringResource(R.string.finance_transaction) }

    Column {
        Row(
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
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SenderAvatar(
                name = financeTransactionAvatarName(tx.merchantName, tx.bankName),
                richAvatars = richAvatars,
                isKnownSender = tx.bankName.isNotBlank(),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = tx.bankName.ifBlank { stringResource(R.string.finance_unknown_bank) },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail,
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
                        text = timestamp,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.16f),
                    ) {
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
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                TransactionExpansionDetails(
                    tx = tx,
                    loadSms = loadSms,
                    balanceGated = balanceGated,
                    balancesRevealed = balancesRevealed,
                    onOpenMessage = { onOpenTransaction(tx) },
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        }
    }
}

/* ------------------------------------------------------------------------- */
/* Shared header                                                             */
/* ------------------------------------------------------------------------- */

@Composable
private fun OverviewSectionHeader(
    title: String,
    onViewAll: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onViewAll, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(text = stringResource(R.string.finance_view_all), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
