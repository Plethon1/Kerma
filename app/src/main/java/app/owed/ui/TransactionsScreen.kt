package app.owed.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.owed.R
import app.owed.data.Amounts
import app.owed.data.Breakdown
import app.owed.data.FeedItem
import app.owed.data.FeedType
import app.owed.data.FlowKind
import app.owed.data.monthBalanceChange
import app.owed.data.monthLending
import app.owed.data.categoryBreakdown
import app.owed.data.inMonth
import app.owed.data.monthTotals
import app.owed.ui.theme.Owed
import java.time.YearMonth
import kotlinx.coroutines.launch

@Composable
fun TransactionsScreen(
    state: AppState?,
    contentPadding: PaddingValues,
    onAdd: () -> Unit,
    onFeedClick: (FeedItem) -> Unit,
    onBudget: (String, Long?) -> Unit = { _, _ -> },
) {
    val c = Owed.colors
    val simple = LocalSimple.current
    val listState = rememberLazyListState()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthText)
    var filter by rememberSaveable { mutableIntStateOf(0) }

    val txns = state?.txns.orEmpty()
    val today = state?.today ?: Long.MAX_VALUE
    val totals = remember(txns, month, today) { monthTotals(txns, month, today) }
    val breakdown = remember(txns, month) { categoryBreakdown(txns, month) }
    // Lent / borrowed / paid back: moves the balance, but it is not spending or income, so it gets its own section
    val lending = remember(state?.debts, state?.payments, month, today) {
        monthLending(state?.debts.orEmpty(), state?.payments.orEmpty(), month, today)
    }
    val balanceChange = remember(totals, lending) { monthBalanceChange(totals, lending) }
    val scope = rememberCoroutineScope()
    val rows = remember(state?.feed, month, filter) {
        state?.feed.orEmpty()
            .filter { it.movesCash && it.inMonth(month) }
            .filter {
                when (filter) {
                    1 -> it.type == FeedType.INCOME
                    2 -> it.type == FeedType.EXPENSE
                    3 -> it.type != FeedType.INCOME && it.type != FeedType.EXPENSE
                    else -> true
                }
            }
    }
    val scheduled = rows.filter { it.pending }.sortedBy { it.day }
    val byDay = rows.filter { !it.pending }.groupBy { it.day }.toSortedMap(compareByDescending<Long> { it })

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            state = listState,
            contentPadding = contentPadding,
        ) {
            item {
                LargeTitle(stringResource(R.string.tab_transactions)) {
                    CircleIconButton(PlusIcon, stringResource(R.string.add), onAdd)
                }
            }
            item {
                MonthSwitcher(month) { monthText = it.toString() }
                Spacer(Modifier.height(8.dp))
                GroupedCard(sheen = true) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        TotalLine(stringResource(R.string.income), totals.income, c.income, "+", totals.incoming)
                        RowSeparator()
                        TotalLine(stringResource(R.string.expense), totals.expenses, c.expense, "−", totals.outgoing)
                        RowSeparator()
                        TotalLine(stringResource(R.string.month_net), totals.net, c.label, "", emptyMap())
                    }
                }
                if (lending.isEmpty()) SectionFooter(stringResource(R.string.repayments_not_income))
            }

            if (lending.isNotEmpty()) {
                item {
                    SectionHeader(stringResource(R.string.lending_month))
                    GroupedCard {
                        Column(Modifier.padding(top = 4.dp)) {
                            var first = true
                            LENDING_ROWS.forEach { (kind, label) ->
                                val v = lending[kind] ?: return@forEach
                                if (!first) RowSeparator(startIndent = 34.dp)
                                first = false
                                LendingLine(
                                    label = stringResource(label),
                                    note = when (kind) {
                                        FlowKind.LENT -> stringResource(R.string.lent_not_expense)
                                        FlowKind.BORROWED -> stringResource(R.string.borrowed_not_income)
                                        else -> null
                                    },
                                    value = v,
                                    sign = if (kind == FlowKind.LENT || kind == FlowKind.I_REPAID) "−" else "+",
                                    color = if (kind == FlowKind.LENT || kind == FlowKind.REPAID_TO_ME) c.receivable else c.payable,
                                )
                            }
                            RowSeparator(startIndent = 0.dp)
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.balance_change_month),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    signedAll(balanceChange),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            RowSeparator(startIndent = 0.dp)
                            ListRow(
                                stringResource(R.string.see_lending_entries),
                                onClick = {
                                    filter = 3
                                    // jump to the list: title, totals, lending, (categories), filter
                                    val target = 3 + (if (breakdown != null && breakdown.items.isNotEmpty()) 1 else 0)
                                    scope.launch { listState.animateScrollToItem(target) }
                                },
                                color = c.blue,
                            ) { Chevron(c.tertiary) }
                        }
                    }
                    SectionFooter(stringResource(R.string.lending_footer_month))
                }
            }

            if (breakdown != null && breakdown.items.isNotEmpty()) {
                item {
                    SectionHeader(stringResource(R.string.spending_by_category))
                    CategoryBars(breakdown.items, breakdown.currency, c.expense)
                }
            }

            // Business mode: monthly budgets per category (this month only)
            if (state != null && !simple && month == YearMonth.now()) {
                item { Budgets(state, onBudget) }
            }

            item {
                Spacer(Modifier.height(18.dp))
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.filter_all),
                        stringResource(R.string.income),
                        stringResource(R.string.expense),
                        stringResource(R.string.debts_short),
                    ),
                    selected = filter,
                    onSelect = { filter = it },
                    compact = true,
                )
            }

            if (rows.isEmpty()) {
                item { EmptyState(stringResource(R.string.no_transactions), stringResource(R.string.no_transactions_body)) }
            }

            if (scheduled.isNotEmpty()) {
                item {
                    SectionHeader(stringResource(R.string.upcoming))
                    GroupedCard {
                        scheduled.forEachIndexed { i, f ->
                            FeedRow(f, { onFeedClick(f) })
                            if (i < scheduled.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }

            byDay.forEach { (day, list) ->
                item(key = "day$day") {
                    SectionHeader(shortDate(day))
                    GroupedCard {
                        list.forEachIndexed { i, f ->
                            FeedRow(f, { onFeedClick(f) }, showDate = false)
                            if (i < list.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }
        }
        CollapsingTitleBar(stringResource(R.string.tab_transactions), listState) {
            CircleIconButton(PlusIcon, stringResource(R.string.add), onAdd)
        }
    }
}

private val LENDING_ROWS = listOf(
    FlowKind.LENT to R.string.flow_lent,
    FlowKind.REPAID_TO_ME to R.string.flow_repaid_to_me,
    FlowKind.BORROWED to R.string.flow_borrowed,
    FlowKind.I_REPAID to R.string.flow_i_repaid,
)

/** "+€720.00 · −$10.00": every currency with its own sign. */
@Composable
private fun signedAll(map: Amounts): String {
    val entries = map.entries.filter { it.value != 0L }
    if (entries.isEmpty()) return moneyAll(emptyMap())
    val locale = currentLocale()
    return entries.sortedByDescending { kotlin.math.abs(it.value) }.joinToString(" · ") { (cur, v) ->
        (if (v > 0) "+" else "−") + app.owed.data.Money.format(kotlin.math.abs(v), cur, locale)
    }
}

@Composable
private fun LendingLine(label: String, note: String?, value: Amounts, sign: String, color: Color) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(color)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (note != null) {
                Text(note, style = MaterialTheme.typography.labelMedium, color = Owed.colors.secondary)
            }
        }
        Spacer(Modifier.width(8.dp))
        val locale = currentLocale()
        Text(
            value.entries.filter { it.value != 0L }.sortedByDescending { it.value }
                .joinToString(" · ") { (cur, v) -> sign + app.owed.data.Money.format(v, cur, locale) },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

@Composable
private fun TotalLine(label: String, value: Amounts, color: Color, sign: String, scheduled: Amounts) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (scheduled.isNotEmpty()) {
                Text(
                    stringResource(R.string.plus_scheduled, moneyAll(scheduled)),
                    style = MaterialTheme.typography.labelMedium,
                    color = Owed.colors.blue,
                )
            }
        }
        Text(
            (if (value.isEmpty()) "" else sign) + moneyAll(value),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (value.isEmpty()) Owed.colors.secondary else color,
        )
    }
}

/** Monthly budgets: how much of each one is used, with a gentle colour change at 80 % and 100 %. */
@Composable
private fun Budgets(state: AppState, onBudget: (String, Long?) -> Unit) {
    val c = Owed.colors
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cur = state.mainCurrency
    var editing by remember { mutableStateOf<String?>(null) }
    var choosing by remember { mutableStateOf(false) }
    SectionHeader(stringResource(R.string.budgets))
    GroupedCard {
        state.budgets.entries.sortedBy { categoryName(ctx, it.key) }.forEach { (cat, budget) ->
            val spent = app.owed.data.monthSpent(state.txns, cat, cur, state.today)
            val ratio = spent.toFloat() / budget.coerceAtLeast(1)
            val tone = when { ratio >= 1f -> c.red; ratio >= 0.8f -> c.orange; else -> c.green }
            Row(
                Modifier.fillMaxWidth().clickable { editing = cat }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryTile(cat, tone, size = 32.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(categoryLabel(cat), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(stringResource(R.string.budget_of, money(spent, cur), money(budget, cur)), style = MaterialTheme.typography.labelMedium, color = tone)
                    }
                    Spacer(Modifier.height(6.dp))
                    ProgressBar(ratio.coerceAtMost(1f), tone)
                }
            }
            RowSeparator(startIndent = 60.dp)
        }
        Box {
            ListRow(stringResource(R.string.budget_add), onClick = { choosing = true }, color = c.blue) {
                Icon(PlusIcon, null, tint = c.blue, modifier = Modifier.size(18.dp))
            }
            IosMenu(choosing, onDismiss = { choosing = false }) {
                (app.owed.data.Categories.forKind(app.owed.data.Txn.EXPENSE) + state.customExpense).distinct()
                    .filter { it !in state.budgets }.forEach { cat ->
                        MenuChoice(categoryLabel(cat), false) { choosing = false; editing = cat }
                    }
            }
        }
    }
    SectionFooter(stringResource(R.string.budget_footer))
    editing?.let { cat ->
        var text by remember(cat) { mutableStateOf(state.budgets[cat]?.let { app.owed.data.Money.plain(it, cur) } ?: "") }
        val cents = app.owed.data.Money.parse(text, cur)
        IosAlert(
            title = stringResource(R.string.budget_for, categoryLabel(cat)),
            message = stringResource(R.string.budget_dialog_body, cur),
            confirmText = stringResource(R.string.save),
            confirmEnabled = cents != null,
            onConfirm = { onBudget(cat, cents); editing = null },
            onDismiss = { editing = null },
        ) {
            AlertField(text, { text = it }, money(0, cur),
                androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            if (state.budgets.containsKey(cat)) {
                Text(stringResource(R.string.budget_remove), color = c.red, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 10.dp).clickable { onBudget(cat, null); editing = null })
            }
        }
    }
}
