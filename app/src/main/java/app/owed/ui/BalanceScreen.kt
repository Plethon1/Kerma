package app.owed.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.owed.R
import app.owed.data.BalanceReport
import app.owed.data.FeedItem
import app.owed.data.FlowKind
import app.owed.data.balanceReport
import app.owed.ui.theme.Owed
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

private val PERIODS = listOf(R.string.period_1m, R.string.period_3m, R.string.period_1y, R.string.filter_all)

/**
 * Opened by tapping "Available balance": how the money got here. A chart you can drag across,
 * the period's movements adding up to today's balance, categories, lending and the full history.
 */
@Composable
fun BalanceScreen(state: AppState, onBack: () -> Unit, onFeedClick: (FeedItem) -> Unit) {
    val c = Owed.colors
    val haptics = rememberHaptics()
    var period by rememberSaveable { mutableIntStateOf(0) }
    var currencyText by rememberSaveable { mutableStateOf(state.mainCurrency) }

    // Every currency that has real money in it, home currency first
    val currencies = remember(state.txns, state.debts, state.mainCurrency) {
        (listOf(state.mainCurrency) + state.txns.map { it.currency } + state.debts.filter { it.cashMoved }.map { it.currency })
            .distinct()
    }
    val currency = currencyText.takeIf { it in currencies } ?: state.mainCurrency
    val today = state.today
    val from: Long? = LocalDate.ofEpochDay(today).let {
        when (period) {
            0 -> it.minusMonths(1)
            1 -> it.minusMonths(3)
            2 -> it.minusYears(1)
            else -> null
        }
    }?.toEpochDay()
    val opening = if (currency == state.mainCurrency) state.openingCents else 0L
    val report = remember(state.debts, state.payments, state.txns, currency, today, from, opening) {
        balanceReport(opening, state.debts, state.payments, state.txns, currency, today, from)
    }

    var scrub by remember(report) { mutableStateOf<Int?>(null) }
    val point = scrub?.let { report.series.getOrNull(it) }
    val shown = point?.second ?: report.end
    val change = shown - report.start
    val up = report.change >= 0
    val lineColor = if (up) c.income else c.expense

    val history = remember(state.feed, currency, report.fromDay, today) {
        state.feed
            .filter { !it.pending && it.movesCash && it.currency == currency && it.day in report.fromDay..today }
            .groupBy { it.day }
            .toSortedMap(compareByDescending<Long> { it })
    }
    val upcoming = remember(state.feed, currency) {
        state.feed.filter { it.pending && it.movesCash && it.currency == currency }.sortedBy { it.day }.take(8)
    }
    val receivable = state.summary.receivable[currency] ?: 0L
    val payable = state.summary.payable[currency] ?: 0L
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize().background(c.bg)) {
        NavBar(title = stringResource(R.string.balance_title), onBack = onBack)
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = navInset + 32.dp),
        ) {
            // ---- big number, Stocks-style: follows your finger on the chart
            item {
                Column(Modifier.padding(top = 4.dp, bottom = 10.dp)) {
                    Text(
                        if (point != null) dateText(point.first) else stringResource(R.string.available_balance),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.secondary,
                    )
                    if (point == null) {
                        AnimatedMoney(
                            mapOf(currency to shown),
                            MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp, letterSpacing = (-1).sp),
                            c.label,
                        )
                    } else {
                        Text(
                            money(shown, currency),
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp, letterSpacing = (-1).sp),
                            color = c.label,
                            maxLines = 1,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val tint = when {
                            change > 0 -> c.income
                            change < 0 -> c.expense
                            else -> c.secondary
                        }
                        Text(
                            (if (change > 0) "▲ +" else if (change < 0) "▼ −" else "") + money(abs(change), currency),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tint,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.change_since, shortDate(report.fromDay, today)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // ---- the chart
            item {
                BalanceChart(
                    report = report,
                    color = lineColor,
                    scrub = scrub,
                    onScrub = { i ->
                        val before = scrub?.let { report.series.getOrNull(it)?.second }
                        val after = i?.let { report.series.getOrNull(it)?.second }
                        // a small tick when you land on a day where money moved
                        if (i != null && (scrub == null || (before != after))) haptics.tick()
                        scrub = i
                    },
                )
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(dateText(report.fromDay), style = MaterialTheme.typography.labelSmall, color = c.tertiary)
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.today), style = MaterialTheme.typography.labelSmall, color = c.tertiary)
                }
                Spacer(Modifier.height(14.dp))
                SegmentedControl(
                    options = PERIODS.map { stringResource(it) },
                    selected = period,
                    onSelect = { period = it; haptics.tick() },
                    compact = true,
                )
                if (currencies.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    ChipRow(currencies, currency) { currencyText = it }
                }
            }

            // ---- how the balance got here: start ± movements = now
            item {
                SectionHeader(stringResource(R.string.balance_how))
                GroupedCard {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        AmountRow(
                            if (from == null) stringResource(R.string.opening_balance)
                            else stringResource(R.string.balance_on, dateText(report.fromDay)),
                            report.start, currency, sign = 0, color = c.secondary,
                        )
                        FLOW_ORDER.forEach { kind ->
                            val cents = report.flows[kind] ?: return@forEach
                            RowSeparator()
                            AmountRow(flowLabel(kind), cents, currency, sign = kind.sign(), color = kind.color(), dot = true)
                        }
                        RowSeparator(startIndent = 0.dp)
                        AmountRow(stringResource(R.string.balance_now), report.end, currency, sign = 0, color = c.label, bold = true)
                    }
                }
                SectionFooter(stringResource(R.string.balance_footer))
            }

            if (report.incomeByCategory.isNotEmpty()) {
                item {
                    SectionHeader(stringResource(R.string.income_by_category))
                    CategoryBars(report.incomeByCategory, currency, c.income)
                }
            }
            if (report.expenseByCategory.isNotEmpty()) {
                item {
                    SectionHeader(stringResource(R.string.spending_by_category))
                    CategoryBars(report.expenseByCategory, currency, c.expense)
                }
            }

            // ---- lending, as it stands right now
            if (receivable != 0L || payable != 0L) {
                item {
                    SectionHeader(stringResource(R.string.lending_now))
                    GroupedCard {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            if (receivable != 0L) {
                                AmountRow(stringResource(R.string.owed_to_me), receivable, currency, sign = 0, color = c.receivable, dot = true, bold = true)
                            }
                            if (receivable != 0L && payable != 0L) RowSeparator()
                            if (payable != 0L) {
                                AmountRow(stringResource(R.string.i_owe), payable, currency, sign = 0, color = c.payable, dot = true, bold = true)
                            }
                        }
                    }
                    SectionFooter(stringResource(R.string.lending_footer))
                }
            }

            if (upcoming.isNotEmpty()) {
                item {
                    SectionHeader(stringResource(R.string.upcoming))
                    GroupedCard {
                        upcoming.forEachIndexed { i, f ->
                            FeedRow(f, { onFeedClick(f) })
                            if (i < upcoming.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }

            // ---- every movement in the period, newest first
            item {
                Text(
                    stringResource(R.string.history),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 28.dp, bottom = 2.dp),
                )
                if (history.isEmpty()) {
                    Text(
                        stringResource(R.string.balance_no_moves),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.secondary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            history.forEach { (day, list) ->
                item(key = "bday$day") {
                    val net = list.sumOf { it.cents * it.type.cashSign }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Box(Modifier.weight(1f)) { SectionHeader(shortDate(day, today)) }
                        Text(
                            (if (net > 0) "+" else if (net < 0) "−" else "") + money(abs(net), currency),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.secondary,
                            modifier = Modifier.padding(end = 16.dp, bottom = 6.dp),
                        )
                    }
                    GroupedCard {
                        list.forEachIndexed { i, f ->
                            FeedRow(f, { onFeedClick(f) }, showDate = false)
                            if (i < list.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }
        }
    }
}

private val FLOW_ORDER = listOf(
    FlowKind.INCOME, FlowKind.EXPENSE, FlowKind.LENT, FlowKind.REPAID_TO_ME, FlowKind.BORROWED, FlowKind.I_REPAID,
)

private fun FlowKind.sign() = when (this) {
    FlowKind.INCOME, FlowKind.REPAID_TO_ME, FlowKind.BORROWED -> 1
    FlowKind.EXPENSE, FlowKind.LENT, FlowKind.I_REPAID -> -1
}

@Composable
private fun FlowKind.color(): Color {
    val c = Owed.colors
    return when (this) {
        FlowKind.INCOME -> c.income
        FlowKind.EXPENSE -> c.expense
        FlowKind.LENT, FlowKind.REPAID_TO_ME -> c.receivable
        FlowKind.BORROWED, FlowKind.I_REPAID -> c.payable
    }
}

@Composable
private fun flowLabel(k: FlowKind): String = stringResource(
    when (k) {
        FlowKind.INCOME -> R.string.income
        FlowKind.EXPENSE -> R.string.expense
        FlowKind.LENT -> R.string.flow_lent
        FlowKind.REPAID_TO_ME -> R.string.flow_repaid_to_me
        FlowKind.BORROWED -> R.string.flow_borrowed
        FlowKind.I_REPAID -> R.string.flow_i_repaid
    }
)

@Composable
private fun AmountRow(
    label: String,
    cents: Long,
    currency: String,
    sign: Int,
    color: Color,
    dot: Boolean = false,
    bold: Boolean = false,
) {
    val c = Owed.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot) {
            Dot(color)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            (if (sign > 0) "+" else if (sign < 0) "−" else "") + money(cents, currency),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = if (dot && bold) color else c.label,
            maxLines = 1,
        )
    }
}

/**
 * Line chart of the daily balance. Touch and slide sideways to read any day
 * (vertical swipes still scroll the page). A dotted line marks where the period started.
 */
@Composable
private fun BalanceChart(report: BalanceReport, color: Color, scrub: Int?, onScrub: (Int?) -> Unit) {
    val c = Owed.colors
    val points = report.series.ifEmpty { listOf(report.toDay to report.end) }
    val n = points.size
    val values = points.map { it.second }
    val lo = minOf(values.min(), report.start)
    val hi = maxOf(values.max(), report.start)
    val reveal = remember(report) { Animatable(0f) }
    LaunchedEffect(report) { reveal.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    val onScrubNow by rememberUpdatedState(onScrub)
    val slop = LocalViewConfiguration.current.touchSlop

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .pointerInput(n) {
                fun index(x: Float): Int =
                    if (n <= 1) 0 else ((x / size.width) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onScrubNow(index(down.position.x))
                    var dx = 0f
                    var dy = 0f
                    var locked = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val d = ch.position - ch.previousPosition
                        dx += abs(d.x); dy += abs(d.y)
                        if (!locked && dy > slop && dy > dx) break        // the user is scrolling the page
                        if (!locked && dx > slop) locked = true
                        if (locked) ch.consume()
                        onScrubNow(index(ch.position.x))
                    }
                    onScrubNow(null)
                }
            }
    ) {
        val top = 10.dp.toPx()
        val bottom = size.height - 10.dp.toPx()
        val w = size.width
        fun x(i: Int) = if (n <= 1) (if (i == 0) 0f else w) else w * i / (n - 1)
        fun y(v: Long) = if (hi == lo) (top + bottom) / 2 else bottom - (bottom - top) * ((v - lo).toFloat() / (hi - lo))

        // where the period started
        val baseY = y(report.start)
        drawLine(
            c.tertiary,
            Offset(0f, baseY),
            Offset(w, baseY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())),
        )

        val line = if (n == 1) {
            Path().apply { moveTo(0f, y(values[0])); lineTo(w, y(values[0])) }
        } else {
            smoothPath(FloatArray(n) { x(it) }, FloatArray(n) { y(values[it]) })
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(w, size.height); lineTo(0f, size.height); close()
        }
        clipRect(right = w * reveal.value) {
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)), startY = top, endY = size.height))
            drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        val i = scrub
        if (i == null) {
            // today, like Stocks: a dot with a soft halo at the end of the line, once it has drawn in
            if (reveal.value >= 1f) {
                val end = Offset(w, y(values.last()))
                drawCircle(color.copy(alpha = 0.18f), radius = 10.dp.toPx(), center = end)
                drawCircle(c.bg, radius = 6.dp.toPx(), center = end)
                drawCircle(color, radius = 4.dp.toPx(), center = end)
            }
            return@Canvas
        }
        val px = if (n == 1) w else x(i)
        val py = y(values[i.coerceIn(0, n - 1)])
        drawLine(c.secondary.copy(alpha = 0.6f), Offset(px, 0f), Offset(px, size.height), strokeWidth = 1.dp.toPx())
        drawCircle(color.copy(alpha = 0.18f), radius = 12.dp.toPx(), center = Offset(px, py))
        drawCircle(c.bg, radius = 7.dp.toPx(), center = Offset(px, py))
        drawCircle(color, radius = 5.dp.toPx(), center = Offset(px, py))
    }
}

/**
 * A smooth line through the points that never overshoots them (monotone cubic, Fritsch–Carlson),
 * so the curve never shows a day higher or lower than it really was.
 */
private fun smoothPath(xs: FloatArray, ys: FloatArray): Path {
    val n = xs.size
    val path = Path()
    path.moveTo(xs[0], ys[0])
    if (n < 2) return path
    val d = FloatArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
    val m = FloatArray(n)
    m[0] = d[0]
    m[n - 1] = d[n - 2]
    for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) / 2f
    for (i in 0 until n - 1) {
        if (d[i] == 0f) {
            m[i] = 0f; m[i + 1] = 0f
        } else {
            val a = m[i] / d[i]
            val b = m[i + 1] / d[i]
            val h = a * a + b * b
            if (h > 9f) {
                val t = 3f / kotlin.math.sqrt(h)
                m[i] = t * a * d[i]; m[i + 1] = t * b * d[i]
            }
        }
    }
    for (i in 0 until n - 1) {
        val dx = (xs[i + 1] - xs[i]) / 3f
        path.cubicTo(xs[i] + dx, ys[i] + m[i] * dx, xs[i + 1] - dx, ys[i + 1] - m[i + 1] * dx, xs[i + 1], ys[i + 1])
    }
    return path
}
