package app.owed.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.owed.R
import app.owed.data.Amounts
import app.owed.data.DEFAULT_CURRENCY
import app.owed.data.DebtStatus
import app.owed.data.FeedItem
import app.owed.ui.theme.Owed
import kotlin.math.roundToLong

@Composable
fun OverviewScreen(
    state: AppState?,
    contentPadding: PaddingValues,
    onAddOwedToMe: () -> Unit,
    onAddIOwe: () -> Unit,
    onAddTxn: () -> Unit,
    onOpenOwedToMe: () -> Unit,
    onOpenIOwe: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenBalance: () -> Unit,
    onFeedClick: (FeedItem) -> Unit,
    onOpenSettings: () -> Unit = {},
    simple: Boolean = false,
    onBook: (Int) -> Unit = {},
    onSearch: () -> Unit = {},
) {
    val c = Owed.colors
    val s = state?.summary
    val listState = rememberLazyListState()
    val feed = state?.feed.orEmpty()
    val upcoming = remember(feed) { feed.filter { it.pending }.sortedBy { it.day }.take(5) }
    val recent = remember(feed) { feed.filter { !it.pending }.take(8) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            state = listState,
            contentPadding = contentPadding,
        ) {
            item {
                LargeTitle(stringResource(R.string.app_name), leading = { SpinningMark(36.dp) }) {
                    if (!simple) CircleIconButton(SearchIcon, stringResource(R.string.search_all), onSearch, iconSize = 20.dp)
                    CircleIconButton(GearIcon, stringResource(R.string.tab_settings), onOpenSettings, iconSize = 21.dp)
                }
            }
            // Business mode: personal and business money in separate books
            if (!simple) item {
                SegmentedControl(
                    options = listOf(stringResource(R.string.book_personal), stringResource(R.string.book_business)),
                    selected = state?.book ?: 0,
                    onSelect = onBook,
                    compact = true,
                )
                Spacer(Modifier.height(12.dp))
            }
            item { TipBubble("overview", stringResource(if (simple) R.string.tip_overview_simple else R.string.tip_overview)) }

            item {
                BalanceCard(
                    cash = s?.cash.orEmpty(),
                    incoming = s?.incoming.orEmpty(),
                    outgoing = s?.outgoing.orEmpty(),
                    net = s?.net.orEmpty(),
                    onClick = onOpenBalance,
                )
            }

            // 2 × 2 tiles, then 3 actions: one 12 dp rhythm, every tile in a row the same height
            item {
                Spacer(Modifier.height(Gap))
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    StatTile(
                        stringResource(R.string.owed_to_me), s?.receivable.orEmpty(), c.receivable, Modifier.weight(1f),
                        overdue = state?.owedToMe.orEmpty().any { it.status == DebtStatus.OVERDUE }, onClick = onOpenOwedToMe,
                    )
                    StatTile(
                        stringResource(R.string.i_owe), s?.payable.orEmpty(), c.payable, Modifier.weight(1f),
                        overdue = state?.iOwe.orEmpty().any { it.status == DebtStatus.OVERDUE }, onClick = onOpenIOwe,
                    )
                }
                Spacer(Modifier.height(Gap))
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    StatTile(stringResource(R.string.total_income), s?.income.orEmpty(), c.income, Modifier.weight(1f), onClick = onOpenTransactions)
                    StatTile(stringResource(R.string.total_expenses), s?.expenses.orEmpty(), c.expense, Modifier.weight(1f), onClick = onOpenTransactions)
                }
                if (simple) {
                    // what the colours mean, in plain words
                    Spacer(Modifier.height(10.dp))
                    ColourLegend()
                }
            }

            // Fast entry
            item {
                Spacer(Modifier.height(Gap))
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    ActionTile(ArrowInIcon, stringResource(R.string.quick_owes_me), c.receivable, Modifier.weight(1f).fillMaxHeight(), dirX = -1f, dirY = 1f, onClick = onAddOwedToMe)
                    ActionTile(ArrowOutIcon, stringResource(R.string.quick_i_owe), c.payable, Modifier.weight(1f).fillMaxHeight(), dirX = 1f, dirY = -1f, onClick = onAddIOwe)
                    ActionTile(SwapIcon, stringResource(R.string.quick_txn), c.blue, Modifier.weight(1f).fillMaxHeight(), dirY = 1f, onClick = onAddTxn)
                }
            }

            // Business mode: where the balance is heading, from what is already planned
            if (!simple && state != null) item { ForecastCard(state) }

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

            item { SectionHeader(stringResource(R.string.recent)) }
            if (recent.isEmpty()) {
                item {
                    GroupedCard {
                        Text(
                            stringResource(R.string.no_activity),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.secondary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    if (state != null && state.openingCents == 0L) SectionFooter(stringResource(R.string.opening_hint))
                }
            } else {
                item {
                    GroupedCard {
                        recent.forEachIndexed { i, f ->
                            FeedRow(f, { onFeedClick(f) })
                            if (i < recent.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }
        }
        CollapsingTitleBar(stringResource(R.string.app_name), listState)
    }
}

/** Wallet-style card: graphite gradient, big rolling balance, incoming / scheduled, net position. */
@Composable
private fun BalanceCard(cash: Amounts, incoming: Amounts, outgoing: Amounts, net: Amounts, onClick: () -> Unit) {
    val c = Owed.colors
    val soft = Color.White.copy(alpha = 0.66f)
    Box(
        Modifier
            .fillMaxWidth()
            .then(if (c.isDark) Modifier else Modifier.shadow(16.dp, HeroShape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)))
            .clip(HeroShape)
            // before the background, so the whole card presses in when tapped
            .clickable(onClickLabel = stringResource(R.string.balance_details), onClick = onClick)
            .background(Brush.linearGradient(0f to c.heroTop, 0.5f to c.heroMid, 1f to c.heroBottom), HeroShape)
            .border(1.dp, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.22f), 0.25f to Color.White.copy(alpha = 0.06f), 1f to Color.Black.copy(alpha = 0.35f)), HeroShape)
    ) {
        // Inner light: green rising from the lower left in light mode, a lamp from the upper right in dark mode
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        listOf(c.heroGlow, Color.Transparent),
                        center = if (c.isDark) Offset(Float.POSITIVE_INFINITY, 0f) else Offset(0f, Float.POSITIVE_INFINITY),
                        radius = if (c.isDark) 700f else 820f,
                    )
                )
        )
        // The K, printed quietly in the corner like the logo on a payment card
        Icon(
            KGlyph,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.38f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 20.dp, end = 20.dp)
                .size(22.dp),
        )
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.available_balance), style = MaterialTheme.typography.bodyMedium, color = soft)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = soft,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            AnimatedMoney(
                cash,
                MaterialTheme.typography.displaySmall.copy(fontSize = if (cash.size > 1) 26.sp else 40.sp, letterSpacing = (-1).sp),
                Color.White,
            )
            if (incoming.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                CardLine(c.teal, stringResource(R.string.incoming_amount, moneyAll(incoming)))
            }
            if (outgoing.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                CardLine(c.orange, stringResource(R.string.scheduled_amount, moneyAll(outgoing)))
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.16f)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.net_position), style = MaterialTheme.typography.bodyMedium, color = soft)
                    Text(
                        stringResource(R.string.net_position_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.42f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(moneyAll(net), style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }
    }
}

/** The spacing between neighbouring tiles and cards on the overview. */
private val Gap = 12.dp

@Composable
private fun CardLine(dot: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(dot, 7.dp)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
    }
}

/** Numbers roll to their new value, like a wallet balance. */
@Composable
fun AnimatedMoney(amounts: Amounts, style: TextStyle, color: Color) {
    if (amounts.size > 1) {
        Text(moneyAll(amounts), style = style, color = color, maxLines = 2)
    } else {
        val entry = amounts.entries.firstOrNull()
        val currency = entry?.key ?: DEFAULT_CURRENCY
        val cents = entry?.value ?: 0L
        val anim = remember { Animatable(cents.toFloat()) }
        LaunchedEffect(cents) { anim.animateTo(cents.toFloat(), tween(700, easing = FastOutSlowInEasing)) }
        val shown = if (anim.isRunning) anim.value.roundToLong() else cents
        Text(money(shown, currency), style = style, color = color, maxLines = 1)
    }
}

@Composable
private fun StatTile(label: String, value: Amounts, color: Color, modifier: Modifier, overdue: Boolean = false, onClick: () -> Unit) {
    GroupedCard(modifier.fillMaxHeight(), onClick = onClick) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(color)
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = Owed.colors.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // something on this side is past its deadline
                if (overdue) {
                    Spacer(Modifier.width(6.dp))
                    OverdueDot(size = 10.dp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                moneyAll(value),
                fontSize = if (value.size > 1) 15.sp else 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                color = if (value.isEmpty()) Owed.colors.secondary else color,
                maxLines = 2,
            )
        }
    }
}

/** The logo coin: tap it and it hops and spins, with a coin chime (a small reward for curious thumbs). */
@Composable
private fun SpinningMark(size: androidx.compose.ui.unit.Dp) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sounds = remember { (ctx.applicationContext as app.owed.OwedApp).sounds }
    val haptics = rememberHaptics()
    val spin = remember { androidx.compose.animation.core.Animatable(0f) }
    val hopY = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    KermaMark(
        size,
        Modifier
            .graphicsLayer {
                rotationY = spin.value
                translationY = hopY.value * size.toPx()
                cameraDistance = 14f * density
            }
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                scope.launch {
                    sounds.play(app.owed.Sound.COIN)
                    haptics.tick()
                    launch {
                        hopY.animateTo(-0.42f, androidx.compose.animation.core.tween(170, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                        hopY.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f))
                    }
                    spin.snapTo(0f)
                    spin.animateTo(720f, androidx.compose.animation.core.tween(720, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    spin.snapTo(0f)
                }
            },
    )
}

/** Green = money coming to you, red = money you owe: said once, plainly, on the home screen. */
@Composable
private fun ColourLegend() {
    val c = Owed.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(c.receivable, 10.dp); Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.legend_green), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(c.payable, 10.dp); Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.legend_red), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
        }
    }
}

/** "In 30 days you'll have …": today's balance plus planned income, bills and debts with deadlines. */
@Composable
private fun ForecastCard(state: AppState) {
    val c = Owed.colors
    var days by rememberSaveable { mutableIntStateOf(30) }
    val cur = state.mainCurrency
    val f = remember(state.summary, state.txns, state.debts, state.payments, state.today, days) {
        app.owed.data.forecast(state.summary.cash[cur] ?: 0L, state.txns, state.debts, state.payments, state.today, days, cur)
    }
    SectionHeader(stringResource(R.string.forecast))
    GroupedCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.forecast_in_days, days), style = MaterialTheme.typography.bodyMedium, color = c.secondary, modifier = Modifier.weight(1f))
                listOf(30, 60, 90).forEach { d ->
                    Spacer(Modifier.width(6.dp))
                    Chip("$d", days == d, c.blue) { days = d }
                }
            }
            RollingText(money(f.end, cur), style = MaterialTheme.typography.headlineSmall, color = if (f.end >= 0) c.label else c.red, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            ForecastLine(f, Modifier.fillMaxWidth().height(64.dp))
            Spacer(Modifier.height(10.dp))
            Row {
                Text("+" + money(f.incoming, cur), style = MaterialTheme.typography.labelLarge, color = c.receivable, modifier = Modifier.weight(1f))
                Text("−" + money(f.outgoing, cur), style = MaterialTheme.typography.labelLarge, color = c.payable)
            }
            if (f.lowest.second < 0) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.forecast_low, dateText(f.lowest.first), money(f.lowest.second, cur)),
                    style = MaterialTheme.typography.labelMedium, color = c.red)
            }
        }
    }
    SectionFooter(stringResource(R.string.forecast_footer))
}

@Composable
private fun ForecastLine(f: app.owed.data.Forecast, modifier: Modifier) {
    val c = Owed.colors
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(f.days, f.end) { reveal.snapTo(0f); reveal.animateTo(1f, androidx.compose.animation.core.tween(650)) }
    androidx.compose.foundation.Canvas(modifier) {
        val vals = f.points.map { it.second }
        val lo = minOf(0L, vals.min()).toFloat(); val hi = maxOf(vals.max(), 1L).toFloat().let { if (it == lo) lo + 1 else it }
        fun y(v: Long) = size.height - (v - lo) / (hi - lo) * size.height
        val step = size.width / (vals.size - 1).coerceAtLeast(1)
        val path = androidx.compose.ui.graphics.Path()
        vals.forEachIndexed { i, v -> val x = i * step; if (i == 0) path.moveTo(x, y(v)) else { path.lineTo(x, y(vals[i - 1])); path.lineTo(x, y(v)) } }
        if (lo < 0) drawLine(c.red.copy(alpha = 0.35f), Offset(0f, y(0)), Offset(size.width, y(0)), strokeWidth = 1f)
        clipRect(right = size.width * reveal.value) {
            drawPath(path, if (f.end >= 0) c.green else c.red, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}
