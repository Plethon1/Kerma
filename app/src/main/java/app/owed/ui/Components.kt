package app.owed.ui

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.owed.R
import app.owed.data.Amounts
import app.owed.data.DEFAULT_CURRENCY
import app.owed.data.DebtStatus
import app.owed.data.DebtUi
import app.owed.data.FeedItem
import app.owed.data.FeedType
import app.owed.data.Money
import app.owed.data.Reliability
import app.owed.ui.theme.Owed
import app.owed.ui.theme.OwedColors
import app.owed.ui.theme.tint
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// ---------- Formatting helpers ----------

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun money(cents: Long, code: String): String = Money.format(cents, code, currentLocale())

/** The user's home currency, provided at the root of the app. */
val LocalMainCurrency = staticCompositionLocalOf { DEFAULT_CURRENCY }

/** Joins several currencies ("€120.00 · $40.00"); an empty map shows 0 in the home currency. */
@Composable
fun moneyAll(map: Amounts): String {
    val locale = currentLocale()
    val entries = map.entries.filter { it.value != 0L }
    if (entries.isEmpty()) return Money.format(0, LocalMainCurrency.current, locale)
    return entries.sortedByDescending { kotlin.math.abs(it.value) }
        .joinToString(" · ") { Money.format(it.value, it.key, locale) }
}

@Composable
fun dateText(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay)
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(currentLocale()))

@Composable
fun monthText(month: YearMonth): String {
    val s = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", currentLocale()))
    return s.replaceFirstChar { it.titlecase(currentLocale()) }
}

@Composable
fun statusLabel(d: DebtUi): String = when (d.status) {
    DebtStatus.SETTLED -> stringResource(R.string.status_settled)
    DebtStatus.OVERDUE -> {
        val n = (-(d.daysToDue ?: 0L)).toInt()
        pluralStringResource(R.plurals.overdue_by, n, n)
    }
    DebtStatus.DUE_SOON, DebtStatus.OPEN -> when (val days = d.daysToDue) {
        null -> if (d.isPartial) stringResource(R.string.status_partial) else stringResource(R.string.status_open)
        0L -> stringResource(R.string.status_due_today)
        else -> pluralStringResource(R.plurals.due_in, days.toInt(), days.toInt())
    }
}

@Composable
fun reliabilityLabel(r: Reliability): String = stringResource(
    when (r) {
        Reliability.GOOD -> R.string.reliable
        Reliability.SOMETIMES_LATE -> R.string.sometimes_late
        Reliability.OFTEN_LATE -> R.string.often_late
    }
)

/** Built-in category name, or null for a category the user typed. */
/** A category's name in the current language (custom ones are shown as typed). */
fun categoryName(ctx: android.content.Context, key: String): String = categoryRes(key)?.let { ctx.getString(it) } ?: key

fun categoryRes(key: String): Int? = when (key) {
    "salary" -> R.string.cat_salary
    "freelance" -> R.string.cat_freelance
    "business" -> R.string.cat_business
    "gift" -> R.string.cat_gift
    "refund" -> R.string.cat_refund
    "food" -> R.string.cat_food
    "groceries" -> R.string.cat_groceries
    "transport" -> R.string.cat_transport
    "housing" -> R.string.cat_housing
    "bills" -> R.string.cat_bills
    "shopping" -> R.string.cat_shopping
    "health" -> R.string.cat_health
    "entertainment" -> R.string.cat_entertainment
    "other_in", "other_out", "" -> R.string.cat_other
    else -> null
}

@Composable
fun categoryLabel(key: String): String = categoryRes(key)?.let { stringResource(it) } ?: key

/** Emoji for built-in categories; a custom category shows its first letter. */
fun categoryEmoji(key: String): String? = when (key) {
    "salary" -> "💼"
    "freelance" -> "💻"
    "business" -> "🏪"
    "gift" -> "🎁"
    "refund" -> "↩️"
    "other_in" -> "✨"
    "food" -> "🍽️"
    "groceries" -> "🛒"
    "transport" -> "🚕"
    "housing" -> "🏠"
    "bills" -> "💡"
    "shopping" -> "🛍️"
    "health" -> "💊"
    "entertainment" -> "🎬"
    "other_out" -> "📦"
    else -> null
}

/** iOS-style rounded-square icon tile for a category. */
@Composable
fun CategoryTile(key: String, color: Color, size: Dp = 36.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        val emoji = categoryEmoji(key)
        if (emoji != null) {
            Text(emoji, fontSize = (size.value * 0.5f).sp)
        } else {
            Text(
                key.trim().take(1).uppercase().ifEmpty { "•" },
                color = color,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.45f).sp,
            )
        }
    }
}

/** "Today", "Yesterday", "14 Dec" (adds the year if it isn't this year). */
@Composable
fun shortDate(day: Long, today: Long = LocalDate.now().toEpochDay()): String {
    val locale = currentLocale()
    return when (day) {
        today -> stringResource(R.string.today)
        today - 1 -> stringResource(R.string.yesterday)
        today + 1 -> stringResource(R.string.tomorrow)
        else -> {
            val date = LocalDate.ofEpochDay(day)
            val skeleton = if (date.year == LocalDate.ofEpochDay(today).year) "dMMM" else "dMMMyyyy"
            val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)
            date.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }
}

@Composable
fun feedTypeLabel(t: FeedType): String = stringResource(
    when (t) {
        FeedType.INCOME -> R.string.feed_income
        FeedType.EXPENSE -> R.string.feed_expense
        FeedType.REPAID_TO_ME -> R.string.feed_repaid_to_me
        FeedType.I_REPAID -> R.string.feed_i_repaid
        FeedType.LENT -> R.string.feed_lent
        FeedType.BORROWED -> R.string.feed_borrowed
        FeedType.NEW_RECEIVABLE -> R.string.feed_new_receivable
        FeedType.NEW_PAYABLE -> R.string.feed_new_payable
    }
)

// ---------- Icons (drawn here, so no large icon library is needed) ----------

// One family: 24-unit grid, 2-unit rounded strokes (like SF Symbols, regular weight).
internal fun strokeIcon(name: String, width: Float = 2.0f, build: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = build,
    ).build()

/** ↙ money coming to me */
val ArrowInIcon: ImageVector = strokeIcon("in") {
    moveTo(17f, 7f); lineTo(7f, 17f)
    moveTo(7f, 9f); lineTo(7f, 17f); lineTo(15f, 17f)
}

/** ↗ money leaving me */
val ArrowOutIcon: ImageVector = strokeIcon("out") {
    moveTo(7f, 17f); lineTo(17f, 7f)
    moveTo(9f, 7f); lineTo(17f, 7f); lineTo(17f, 15f)
}

/** ⇅ transactions */
val SwapIcon: ImageVector = strokeIcon("swap") {
    moveTo(8f, 4f); lineTo(8f, 20f)
    moveTo(4f, 8f); lineTo(8f, 4f); lineTo(12f, 8f)
    moveTo(16f, 20f); lineTo(16f, 4f)
    moveTo(12f, 16f); lineTo(16f, 20f); lineTo(20f, 16f)
}

val HomeIcon: ImageVector = strokeIcon("HomeIcon") {
    moveTo(3.5f, 11f); lineTo(12f, 4f); lineTo(20.5f, 11f)
    moveTo(6f, 9.5f); lineTo(6f, 18.5f); quadTo(6f, 20f, 7.5f, 20f)
    lineTo(16.5f, 20f); quadTo(18f, 20f, 18f, 18.5f); lineTo(18f, 9.5f)
    moveTo(10f, 20f); lineTo(10f, 15.5f); quadTo(10f, 14.5f, 11f, 14.5f)
    lineTo(13f, 14.5f); quadTo(14f, 14.5f, 14f, 15.5f); lineTo(14f, 20f)
}

val GearIcon: ImageVector = strokeIcon("GearIcon") {
    moveTo(10.08f, 5.06f); lineTo(10.42f, 2.53f); lineTo(13.58f, 2.53f)
    lineTo(13.92f, 5.06f); lineTo(15.55f, 5.73f); lineTo(17.57f, 4.18f)
    lineTo(19.82f, 6.43f); lineTo(18.27f, 8.45f); lineTo(18.94f, 10.08f)
    lineTo(21.47f, 10.42f); lineTo(21.47f, 13.58f); lineTo(18.94f, 13.92f)
    lineTo(18.27f, 15.55f); lineTo(19.82f, 17.57f); lineTo(17.57f, 19.82f)
    lineTo(15.55f, 18.27f); lineTo(13.92f, 18.94f); lineTo(13.58f, 21.47f)
    lineTo(10.42f, 21.47f); lineTo(10.08f, 18.94f); lineTo(8.45f, 18.27f)
    lineTo(6.43f, 19.82f); lineTo(4.18f, 17.57f); lineTo(5.73f, 15.55f)
    lineTo(5.06f, 13.92f); lineTo(2.53f, 13.58f); lineTo(2.53f, 10.42f)
    lineTo(5.06f, 10.08f); lineTo(5.73f, 8.45f); lineTo(4.18f, 6.43f)
    lineTo(6.43f, 4.18f); lineTo(8.45f, 5.73f); close()
    moveTo(9f, 12f); arcToRelative(3f, 3f, 0f, true, true, 6f, 0f); arcToRelative(3f, 3f, 0f, true, true, -6f, 0f); close()
}

val PlusIcon: ImageVector = strokeIcon("PlusIcon") {
    moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f)
    lineTo(19f, 12f)
}

val ShareIcon: ImageVector = strokeIcon("ShareIcon") {
    moveTo(12f, 3.5f); lineTo(12f, 14.5f); moveTo(8.2f, 7.3f)
    lineTo(12f, 3.5f); lineTo(15.8f, 7.3f); moveTo(8.5f, 10f)
    lineTo(7.5f, 10f); quadTo(5.5f, 10f, 5.5f, 12f); lineTo(5.5f, 18.5f)
    quadTo(5.5f, 20.5f, 7.5f, 20.5f); lineTo(16.5f, 20.5f); quadTo(18.5f, 20.5f, 18.5f, 18.5f)
    lineTo(18.5f, 12f); quadTo(18.5f, 10f, 16.5f, 10f); lineTo(15.5f, 10f)
}

val PencilIcon: ImageVector = strokeIcon("PencilIcon") {
    moveTo(4.5f, 19.5f); lineTo(5.3f, 15.8f); lineTo(15.2f, 5.9f)
    quadTo(16.6f, 4.5f, 18f, 5.9f); lineTo(18.1f, 6f); quadTo(19.5f, 7.4f, 18.1f, 8.8f)
    lineTo(8.2f, 18.7f); close(); moveTo(13.6f, 7.5f)
    lineTo(16.5f, 10.4f)
}

val TrashIcon: ImageVector = strokeIcon("TrashIcon") {
    moveTo(4f, 6.5f); lineTo(20f, 6.5f); moveTo(9f, 6.5f)
    lineTo(9f, 5f); quadTo(9f, 3.8f, 10.2f, 3.8f); lineTo(13.8f, 3.8f)
    quadTo(15f, 3.8f, 15f, 5f); lineTo(15f, 6.5f); moveTo(6f, 6.5f)
    lineTo(6.9f, 18.6f); quadTo(7f, 20.2f, 8.6f, 20.2f); lineTo(15.4f, 20.2f)
    quadTo(17f, 20.2f, 17.1f, 18.6f); lineTo(18f, 6.5f); moveTo(10f, 10.5f)
    lineTo(10f, 16.2f); moveTo(14f, 10.5f); lineTo(14f, 16.2f)
}

val BackIcon: ImageVector = strokeIcon("BackIcon", 2.4f) {
    moveTo(14.5f, 4.5f); lineTo(7f, 12f); lineTo(14.5f, 19.5f)
}

val UpDownIcon: ImageVector = strokeIcon("UpDownIcon") {
    moveTo(8f, 9.5f); lineTo(12f, 5.5f); lineTo(16f, 9.5f)
    moveTo(8f, 14.5f); lineTo(12f, 18.5f); lineTo(16f, 14.5f)
}


val ContactIcon: ImageVector = strokeIcon("ContactIcon") {
    moveTo(2.5f, 12f); arcToRelative(9.5f, 9.5f, 0f, true, true, 19f, 0f); arcToRelative(9.5f, 9.5f, 0f, true, true, -19f, 0f); close()
    moveTo(8.7f, 10f); arcToRelative(3.3f, 3.3f, 0f, true, true, 6.6f, 0f); arcToRelative(3.3f, 3.3f, 0f, true, true, -6.6f, 0f); close()
    moveTo(6.4f, 18.6f); quadTo(8.2f, 15.3f, 12f, 15.3f); quadTo(15.8f, 15.3f, 17.6f, 18.6f)
}

/** A magnifying glass: search everything */
val SearchIcon: ImageVector = strokeIcon("SearchIcon") {
    moveTo(4.5f, 10.5f); arcToRelative(6f, 6f, 0f, true, true, 12f, 0f); arcToRelative(6f, 6f, 0f, true, true, -12f, 0f); close()
    moveTo(15f, 15f); lineTo(20f, 20f)
}

/** A paper receipt with a torn edge */
val ReceiptIcon: ImageVector = strokeIcon("ReceiptIcon") {
    moveTo(6f, 3.5f); lineTo(18f, 3.5f); lineTo(18f, 20.5f); lineTo(16f, 19f); lineTo(14f, 20.5f)
    lineTo(12f, 19f); lineTo(10f, 20.5f); lineTo(8f, 19f); lineTo(6f, 20.5f); close()
    moveTo(9f, 8f); lineTo(15f, 8f); moveTo(9f, 11.5f); lineTo(15f, 11.5f); moveTo(9f, 15f); lineTo(12.5f, 15f)
}

/** Two people: groups (split bills) */
val GroupIcon: ImageVector = strokeIcon("GroupIcon") {
    moveTo(6f, 8.5f); arcToRelative(3f, 3f, 0f, true, true, 6f, 0f); arcToRelative(3f, 3f, 0f, true, true, -6f, 0f); close()
    moveTo(3.2f, 19.5f); quadTo(4f, 14.2f, 9f, 14.2f); quadTo(14f, 14.2f, 14.8f, 19.5f)
    moveTo(14.6f, 5.4f); arcToRelative(2.6f, 2.6f, 0f, true, true, 1.8f, 4.9f)
    moveTo(17.2f, 13.6f); quadTo(20.2f, 14.4f, 20.8f, 18.5f)
}

/** The Kerma K on its own (the logo's strokes), for monochrome use such as the balance card. */
val KGlyph: ImageVector = ImageVector.Builder(
    name = "k",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 54f,
    viewportHeight = 54f,
).addGroup(translationX = -28.5f, translationY = -27f).path(
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 11f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
) {
    moveTo(42f, 33f); lineTo(42f, 75f)
    moveTo(68f, 33f); lineTo(44.5f, 56.5f)
    moveTo(53.5f, 47.5f); lineTo(69f, 75f)
}.clearGroup().build()

// ---------- Brand ----------

/** The Kerma app mark: a coin with a K of two arrows (money out, money in) on Kerma green. */
@Composable
fun KermaMark(size: Dp, modifier: Modifier = Modifier) {
    // the app icon itself: the gold K coin on Kerma green
    Image(
        painterResource(R.drawable.kerma_mark),
        contentDescription = null,
        modifier = modifier.size(size).clip(RoundedCornerShape(size * 0.2237f)), // Apple's icon corner ratio
    )
}

// ---------- Building blocks ----------

/**
 * The one surface every card, tile and round button is made of: the balance card's soft
 * vertical tone with a hairline rim, floating on a faint shadow in light mode.
 * When tappable, the whole surface presses in a little and glows from the finger.
 */
fun Modifier.kermaSurface(
    c: OwedColors,
    shape: Shape,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    shadow: Dp = 10.dp,
): Modifier = this
    .then(if (c.depthShadow.alpha > 0f && shadow > 0.dp) Modifier.shadow(shadow, shape, ambientColor = c.depthShadow, spotColor = c.depthShadow) else Modifier)
    // clip first so the touch glow stays inside the rounded corners
    .clip(shape)
    // the click sits before the background, so the whole surface (not just its text) presses in
    .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
    // three-stop midtone: lit top, soft middle, deeper bottom
    .background(Brush.verticalGradient(0f to c.cardTop, 0.45f to c.cardMidtone, 1f to c.cardBottom), shape)
    // the bevel: a lighter top edge fading into the rim, a darker bottom edge
    .border(0.75.dp, Brush.verticalGradient(0f to c.bevelTop, 0.2f to c.rim, 0.8f to c.rim, 1f to c.bevelBottom), shape)

/** The page background: the colour of the page with a faint wash at the top. */
fun Modifier.kermaPage(c: OwedColors): Modifier =
    background(Brush.verticalGradient(0f to c.bgWashTop, 0.4f to c.bg, 1f to c.bg))

/** iOS "inset grouped" card. [modifier] sizes the card (weight, height); [onClick] makes all of it tappable. */
@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    sheen: Boolean = false,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Owed.colors
    Box(modifier.fillMaxWidth().kermaSurface(c, CardShape, onClick, onClickLabel)) {
        // the balance card's soft light, for the cards that lead a screen (dark mode only)
        if (sheen && c.cardShadow.alpha == 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.07f), Color.Transparent),
                            center = Offset(Float.POSITIVE_INFINITY, 0f),
                            radius = 900f,
                        )
                    )
            )
        }
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

/** Corner radii, so every surface of a kind matches. */
val CardShape = RoundedCornerShape(18.dp)
val HeroShape = RoundedCornerShape(24.dp)
val ControlShape = RoundedCornerShape(12.dp)

@Composable
fun RowSeparator(startIndent: Dp = 16.dp) {
    Box(
        Modifier
            .padding(start = startIndent)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Owed.colors.separator)
    )
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(currentLocale()),
        style = MaterialTheme.typography.labelMedium,
        color = Owed.colors.secondary,
        modifier = modifier.padding(start = 16.dp, top = 24.dp, bottom = 6.dp),
    )
}

@Composable
fun SectionFooter(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Owed.colors.secondary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
    )
}

/** Large title with trailing actions, like an iOS root screen. */
@Composable
fun LargeTitle(
    title: String,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.displaySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
    }
}

@Composable
fun Avatar(
    name: String,
    color: Color,
    size: Dp = 40.dp,
    overdue: Boolean = false,
    ring: Color = Owed.colors.cardMid,
    photoId: Long? = null,
    modifier: Modifier = Modifier,
) {
    val photo = rememberPhoto(photoId)
    val initials = name.trim().split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "?" }
    Box(modifier.size(size)) {
        // iOS-contacts look: soft vertical gradient with white initials, or the person's photo
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.30f), color))),
            contentAlignment = Alignment.Center,
        ) {
            if (photo != null) {
                androidx.compose.foundation.Image(
                    photo, contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(initials, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp)
            }
        }
        // Red dot: something with this person is past its deadline (money lent or borrowed)
        if (overdue) OverdueDot(Modifier.align(Alignment.TopEnd), size = size * 0.3f, ring = ring)
    }
}

/** Small red dot with a ring in the background colour, like an app badge. */
@Composable
fun OverdueDot(modifier: Modifier = Modifier, size: Dp = 12.dp, ring: Color = Owed.colors.cardMid) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(ring)
            .padding(size * 0.17f)
            .clip(CircleShape)
            .background(Owed.colors.red)
    )
}

@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 36.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    val tint by animateColorAsState(color, label = "pill")
    RollingText(
        text,
        color = tint,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        modifier = modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Tappable chip; filled when selected. */
@Composable
fun Chip(text: String, selected: Boolean, color: Color = Owed.colors.blue, onClick: () -> Unit) {
    // fill: the colour sweeps in from the start edge when chosen, and drains back out
    val fill by animateFloatAsState(if (selected) 1f else 0f, tween(if (selected) 260 else 180, easing = FastOutSlowInEasing), label = "chipFill")
    val fg by animateColorAsState(if (selected) Color.White else color, label = "chipText")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = fg,
        maxLines = 1,
        modifier = Modifier
            .hop(selected)
            .clip(CircleShape)
            .drawBehind {
                drawRect(color.copy(alpha = 0.12f))
                if (fill > 0f) {
                    val w = size.width * fill
                    drawRect(color, topLeft = Offset(if (rtl) size.width - w else 0f, 0f), size = Size(w, size.height))
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** iOS-style segmented control. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val c = Owed.colors
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.fill)
            .padding(2.dp)
    ) {
        val w = maxWidth / options.size.coerceAtLeast(1)
        // the white pill glides to the chosen segment, like iOS
        val x by animateDpAsState(w * selected.coerceAtLeast(0), spring(dampingRatio = 0.78f, stiffness = 520f), label = "seg")
        if (selected in options.indices) {
            Box(
                Modifier
                    .offset(x = x)
                    .width(w)
                    .fillMaxHeight()
                    .shadow(1.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.segment)
            )
        }
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                val isSel = i == selected
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        color = c.label,
                        modifier = Modifier.padding(horizontal = 4.dp).hop(isSel),
                    )
                }
            }
        }
    }
}

/** Screen-Time-style bars: each category's amount, its share (when there are several) and a bar. */
@Composable
fun CategoryBars(items: List<Pair<String, Long>>, currency: String, color: Color) {
    val c = Owed.colors
    val top = items.take(6)
    val rest = items.drop(6).sumOf { it.second }
    val rows = if (rest > 0) top + ("…" to rest) else top
    val total = items.sumOf { it.second }.coerceAtLeast(1)
    val max = rows.maxOf { it.second }.coerceAtLeast(1)
    val shares = rows.size > 1
    GroupedCard {
        Column(Modifier.padding(vertical = 6.dp)) {
            rows.forEachIndexed { i, (cat, cents) ->
                val fraction by animateFloatAsState(cents.toFloat() / max, label = "bar")
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryTile(cat, color, size = 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (cat == "…") stringResource(R.string.other_categories) else categoryLabel(cat),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (shares) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${(cents * 100 / total).toInt().coerceAtLeast(if (cents > 0) 1 else 0)}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.secondary,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(money(cents, currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(c.fill)
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(color.copy(alpha = 1f - i * 0.11f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProgressBar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(progress, label = "progress")
    Box(
        modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(Owed.colors.fill)
    ) {
        Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** Round button made of the card surface, like the glass buttons in iOS toolbars. */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = Owed.colors.blue,
    iconSize: Dp = 20.dp,
) {
    // 38 dp to look at, 48 dp to touch (accessibility minimum)
    Box(
        Modifier.minimumInteractiveComponentSize().size(38.dp).kermaSurface(Owed.colors, CircleShape, onClick, shadow = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(iconSize).then(if (icon === PlusIcon) Modifier.plusToCross() else Modifier))
    }
}

/** Several toolbar actions in one capsule (share · edit · delete), each with its own glow. */
@Composable
fun ButtonGroup(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.height(38.dp).kermaSurface(Owed.colors, CircleShape, shadow = 4.dp).padding(horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun GroupButton(icon: ImageVector, contentDescription: String, tint: Color = Owed.colors.blue, iconModifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 40.dp, height = 32.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = iconModifier.size(20.dp))
    }
}

/** Tinted, rounded action button (like iOS "gray" buttons with a tint). */
@Composable
fun TintButton(text: String, color: Color, modifier: Modifier = Modifier, confirm: Boolean = false, onClick: () -> Unit) {
    var done by remember { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(done) {
        if (done) { kotlinx.coroutines.delay(420); onClick(); done = false }
    }
    val bg by animateColorAsState(if (done) color.copy(alpha = 0.28f) else color.copy(alpha = 0.14f), label = "tint")
    Box(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(enabled = !done) { taps++; if (confirm) done = true else onClick() },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = done,
            transitionSpec = {
                (androidx.compose.animation.scaleIn(spring(dampingRatio = 0.55f, stiffness = 520f), initialScale = 0.6f) + androidx.compose.animation.fadeIn()) togetherWith
                    androidx.compose.animation.fadeOut(tween(90))
            },
            label = "tintDone",
        ) { isDone ->
            if (isDone) {
                DrawnCheck(color, 22.dp)
            } else {
                // letter roll: the label's letters roll over one after another on each tap
                LetterRoll(
                    text, taps, color = color,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

/** Apple-Cash-style action: an icon in a soft tinted circle, a short label under it. */
@Composable
fun ActionTile(icon: ImageVector, label: String, color: Color, modifier: Modifier = Modifier, dirX: Float = 0f, dirY: Float = 0f, onClick: () -> Unit) {
    val c = Owed.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var taps by remember { mutableIntStateOf(0) }
    Column(
        modifier
            .then(if (c.depthShadow.alpha > 0f) Modifier.shadow(10.dp, CardShape, ambientColor = c.depthShadow, spotColor = c.depthShadow) else Modifier)
            .clip(CardShape)
            .clickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current) { taps++; onClick() }
            .background(Brush.verticalGradient(0f to c.cardTop, 0.45f to c.cardMidtone, 1f to c.cardBottom), CardShape)
            .border(0.75.dp, Brush.verticalGradient(0f to c.bevelTop, 0.2f to c.rim, 0.8f to c.rim, 1f to c.bevelBottom), CardShape)
            .padding(top = 14.dp, bottom = 12.dp, start = 6.dp, end = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.24f), color.copy(alpha = 0.12f))))
                .border(0.75.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (c.isDark) 0.16f else 0.7f), Color.Transparent)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            RelayIcon(icon, color, trigger = taps, dirX = dirX, dirY = dirY, distance = 8.dp, modifier = Modifier.size(20.dp).tilt(pressed))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Navigation bar for pushed screens: a round back button on the left, the title centred,
 * actions on the right; the same height as the bar the tab screens collapse into.
 */
@Composable
fun NavBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(NavBarHeight)
            .padding(horizontal = 16.dp)
    ) {
        Box(Modifier.align(Alignment.CenterStart)) {
            CircleIconButton(BackIcon, stringResource(R.string.back), onBack, iconSize = 18.dp)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
        )
        Row(
            Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = trailing,
        )
    }
}

val NavBarHeight = 54.dp

/** Borderless text field row for use inside a GroupedCard. */
@Composable
fun FormField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    trailing: (@Composable () -> Unit)? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
) {
    val c = Owed.colors
    val focus = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .traceUnderline(isFocused, c.blue) // tracing line: draws itself under the field you are typing in
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
            if (value.isEmpty()) Text(placeholder, style = textStyle, color = c.tertiary)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = textStyle.copy(color = if (textStyle.color.isSpecified) textStyle.color else c.label),
                cursorBrush = SolidColor(c.blue),
                // "Done" closes the keyboard, which brings the amount keypad back
                keyboardOptions = if (singleLine) keyboard.copy(imeAction = ImeAction.Done) else keyboard,
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused; onFocusChange?.invoke(it.isFocused) },
            )
        }
        trailing?.invoke()
    }
}

/** iOS search field. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Owed.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.fill)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Search, null, tint = c.secondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(stringResource(R.string.search), color = c.secondary, style = MaterialTheme.typography.bodyLarge)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.label),
                cursorBrush = SolidColor(c.blue),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Default.Close,
                stringResource(R.string.cancel),
                tint = c.secondary,
                modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onChange("") },
            )
        }
    }
}

/** Tappable list row (settings style). */
@Composable
fun ListRow(
    title: String,
    onClick: () -> Unit,
    color: Color = Owed.colors.label,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    var taps by remember { mutableIntStateOf(0) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { taps++; onClick() }
            .heightIn(min = 50.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = color, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        CompositionLocalProvider(LocalRelay provides taps) { trailing() }
    }
}

/** ‹ December 2026 › */
@Composable
fun MonthSwitcher(month: YearMonth, onChange: (YearMonth) -> Unit) {
    val c = Owed.colors
    var back by remember { mutableIntStateOf(0) }
    var next by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RelayIcon(
            Icons.AutoMirrored.Filled.KeyboardArrowLeft, c.blue, trigger = back, dirX = -1f,
            modifier = Modifier.size(36.dp).clip(CircleShape).clickable { back++; onChange(month.minusMonths(1)) }.padding(4.dp),
        )
        SlideSwitch(month, forward = { a, b -> b > a }, modifier = Modifier.weight(1f)) { m ->
            Text(
                monthText(m),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        RelayIcon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight, c.blue, trigger = next,
            modifier = Modifier.size(36.dp).clip(CircleShape).clickable { next++; onChange(month.plusMonths(1)) }.padding(4.dp),
        )
    }
}

/** One line of activity: income, expense, repayment or new debt. */
@Composable
fun FeedRow(item: FeedItem, onClick: (() -> Unit)?, showDate: Boolean = true) {
    val c = Owed.colors
    val tint = item.type.tint()
    val title = when {
        item.personName != null -> item.personName
        item.txn != null -> categoryLabel(item.txn.category)
        else -> ""
    }
    val today = LocalDate.now().toEpochDay()
    val whenText = when {
        item.pending -> {
            val n = (item.day - today).toInt()
            stringResource(R.string.scheduled) + " · " +
                if (n == 1) stringResource(R.string.tomorrow) else pluralStringResource(R.plurals.in_days, n, n)
        }
        showDate -> shortDate(item.day, today)
        else -> null
    }
    val detail = listOfNotNull(
        if (item.txn != null) null else feedTypeLabel(item.type),
        item.title.takeIf { it.isNotBlank() },
        whenText,
        item.txn?.repeat?.takeIf { it != 0 }?.let { "↻ " + repeatLabel(it) },
    ).joinToString(" · ")
    val amount = money(item.cents, item.currency)
    val signed = when (item.type.cashSign) {
        1 -> "+$amount"
        -1 -> "−$amount"
        else -> amount
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            item.txn != null -> CategoryTile(item.txn.category, tint)
            item.personName != null -> Avatar(item.personName, tint, size = 36.dp, photoId = item.personId)
            else -> IconBadge(if (item.type.cashSign >= 0) ArrowInIcon else ArrowOutIcon, tint)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = MaterialTheme.typography.labelMedium,
                color = if (item.pending) c.blue else c.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            signed,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = when {
                item.pending -> c.secondary
                item.movesCash -> tint
                else -> c.secondary
            },
            maxLines = 1,
        )
    }
}

@Composable
fun repeatLabel(code: Int): String = stringResource(
    when (app.owed.data.Repeat.kind(code)) {
        app.owed.data.Repeat.WEEKLY -> R.string.repeat_weekly
        app.owed.data.Repeat.MONTHLY -> R.string.repeat_monthly
        app.owed.data.Repeat.YEARLY -> R.string.repeat_yearly
        else -> R.string.repeat_never
    }
)

/**
 * One-time tip: a small bubble with a plain-words hint, shown until it is dismissed once.
 * Each [key] is shown only once on this phone (Settings can show them all again).
 */
@Composable
fun TipBubble(key: String, text: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var visible by remember(key) { mutableStateOf(!app.owed.UiPrefs.tipSeen(ctx, key)) }
    val c = Owed.colors
    androidx.compose.animation.AnimatedVisibility(
        visible,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(),
        modifier = modifier,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.blue.copy(alpha = 0.10f))
                .border(1.dp, c.blue.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text("💡", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.label, modifier = Modifier.weight(1f).padding(top = 1.dp))
            Text(
                stringResource(R.string.tip_got_it), color = c.blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { app.owed.UiPrefs.markTip(ctx, key); visible = false }.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}
