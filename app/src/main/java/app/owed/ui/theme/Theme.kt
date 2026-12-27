package app.owed.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.owed.R
import androidx.compose.ui.unit.sp
import app.owed.data.DebtStatus
import app.owed.data.FeedType
import app.owed.data.Reliability

/** Apple system colours (iOS HIG), light + dark variants. */
@Immutable
data class OwedColors(
    val green: Color,
    val blue: Color,
    val orange: Color,
    val red: Color,
    val teal: Color,
    val gray: Color,
    val bg: Color,
    val card: Color,
    val segment: Color,
    val label: Color,
    val secondary: Color,
    val tertiary: Color,
    val separator: Color,
    val fill: Color,
    val bar: Color,
    /** iOS alert / keypad key background. */
    val alert: Color,
    /** Sheets sit one level above the page (matters in dark mode). */
    val bgElevated: Color,
    val cardElevated: Color,
    /** Wallet-style balance card gradient. */
    val heroTop: Color,
    val heroBottom: Color,
    /** Every card: a soft vertical tone, lighter at the top, with a hairline rim (the balance card's look, quieter). */
    val cardTop: Color,
    val cardBottom: Color,
    val rim: Color,
    /** Light mode only: cards float on a very soft shadow. */
    val cardShadow: Color,
    /** Touch feedback. */
    val glow: Color,
    val wash: Color,
    // ---- 3D midtones (v2.6): grey layers in dark mode, a breath of green in light mode
    /** The card's middle stop, between [cardTop] and [cardBottom]. */
    val cardMidtone: Color = cardTop,
    /** Light along the top edge and shade along the bottom: the bevel that lifts a surface. */
    val bevelTop: Color = Color.Transparent,
    val bevelBottom: Color = Color.Transparent,
    /** The soft shadow under raised surfaces (green-tinted in light mode, deep in dark mode). */
    val depthShadow: Color = cardShadow,
    /** A faint wash at the top of every page. */
    val bgWashTop: Color = bg,
    val heroMid: Color = heroTop,
    /** The balance card's inner light: green from below in light mode, white from above in dark mode. */
    val heroGlow: Color = Color.Transparent,
) {
    val isDark: Boolean get() = cardShadow.alpha == 0f

    /**
     * The same palette one level up, for sheets: in dark mode the page lifts to #1C1C1E,
     * so cards and keys lift with it and keep their edge.
     */
    fun raised(): OwedColors =
        if (cardShadow.alpha > 0f) copy(bg = bgElevated, card = cardElevated)
        else copy(
            bg = bgElevated, bgWashTop = bgElevated, card = cardElevated,
            cardTop = Color(0xFF3A3A3D), cardMidtone = Color(0xFF2F2F32), cardBottom = Color(0xFF262629),
        )

    /** The card tone around the middle (for rings and row backgrounds that sit on a card). */
    val cardMid get() = androidx.compose.ui.graphics.lerp(cardTop, cardBottom, 0.45f)
    /** Money owed to me (not yet received). */
    val receivable get() = green
    /** Money I owe. */
    val payable get() = red
    /** Money actually received as income. */
    val income get() = teal
    /** Spending. Muted orange so it never looks like a debt. */
    val expense get() = orange
}

val LightOwed = OwedColors(
    green = Color(0xFF34C759),
    blue = Color(0xFF007AFF),
    orange = Color(0xFFE8890C),
    red = Color(0xFFFF3B30),
    teal = Color(0xFF0E9F8E),
    gray = Color(0xFF8E8E93),
    bg = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    segment = Color(0xFFFFFFFF),
    label = Color(0xFF000000),
    secondary = Color(0x993C3C43),
    tertiary = Color(0x4D3C3C43),
    separator = Color(0x4A3C3C43),
    fill = Color(0x1F767680),
    bar = Color(0xFFF8F8FA),
    alert = Color(0xFFF2F2F2),
    bgElevated = Color(0xFFF2F2F7),
    cardElevated = Color(0xFFFFFFFF),
    heroTop = Color(0xFF34343A),
    heroBottom = Color(0xFF111113),
    cardTop = Color(0xFFFFFFFF),
    cardBottom = Color(0xFFF2FAF5),
    rim = Color(0x240EA371),
    cardShadow = Color(0x14000000),
    glow = Color(0x2E8E8E93),
    wash = Color(0x0A000000),
    cardMidtone = Color(0xFFFAFDFB),
    bevelTop = Color(0xE6FFFFFF),
    bevelBottom = Color(0x140EA371),
    depthShadow = Color(0x2E0EA371),
    bgWashTop = Color(0xFFE6F4EC),
    heroMid = Color(0xFF1C1C1E),
    heroGlow = Color(0x8C0EA371),
)

val DarkOwed = OwedColors(
    green = Color(0xFF30D158),
    blue = Color(0xFF0A84FF),
    orange = Color(0xFFFF9F0A),
    red = Color(0xFFFF453A),
    teal = Color(0xFF3FD0BC),
    gray = Color(0xFF8E8E93),
    bg = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    segment = Color(0xFF636366),
    label = Color(0xFFFFFFFF),
    secondary = Color(0x99EBEBF5),
    tertiary = Color(0x4DEBEBF5),
    separator = Color(0x99545458),
    fill = Color(0x3D767680),
    bar = Color(0xFF121214),
    alert = Color(0xFF2C2C2E),
    bgElevated = Color(0xFF1C1C1E),
    cardElevated = Color(0xFF2C2C2E),
    heroTop = Color(0xFF48484C),
    heroBottom = Color(0xFF161617),
    cardTop = Color(0xFF323235),
    cardBottom = Color(0xFF1A1A1C),
    rim = Color(0x12FFFFFF),
    cardShadow = Color(0x00000000),
    glow = Color(0x2EFFFFFF),
    wash = Color(0x0DFFFFFF),
    cardMidtone = Color(0xFF252527),
    bevelTop = Color(0x1FFFFFFF),
    bevelBottom = Color(0x80000000),
    depthShadow = Color(0xB3000000),
    bgWashTop = Color(0xFF141416),
    heroMid = Color(0xFF2C2C2F),
    heroGlow = Color(0x29FFFFFF),
)

val LocalOwed = staticCompositionLocalOf { LightOwed }

object Owed {
    val colors: OwedColors
        @Composable get() = LocalOwed.current
}

/** Deadline status: blue on track, orange due soon, red overdue, green settled. */
@Composable
fun DebtStatus.tint(): Color = when (this) {
    DebtStatus.SETTLED -> Owed.colors.green
    DebtStatus.OPEN -> Owed.colors.blue
    DebtStatus.DUE_SOON -> Owed.colors.orange
    DebtStatus.OVERDUE -> Owed.colors.red
}

@Composable
fun Reliability.tint(): Color = when (this) {
    Reliability.GOOD -> Owed.colors.green
    Reliability.SOMETIMES_LATE -> Owed.colors.orange
    Reliability.OFTEN_LATE -> Owed.colors.red
}

@Composable
fun FeedType.tint(): Color = when (this) {
    FeedType.INCOME -> Owed.colors.income
    FeedType.EXPENSE -> Owed.colors.expense
    FeedType.REPAID_TO_ME, FeedType.NEW_RECEIVABLE, FeedType.LENT -> Owed.colors.receivable
    FeedType.I_REPAID, FeedType.NEW_PAYABLE, FeedType.BORROWED -> Owed.colors.payable
}

/** Direction colour: green for money owed to me, red for money I owe. */
@Composable
fun directionTint(theyOweMe: Boolean): Color = if (theyOweMe) Owed.colors.receivable else Owed.colors.payable

/** Inter: open-source (SIL OFL), the closest free match to Apple's San Francisco. Full Greek support. */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

// Sizes follow the iOS Dynamic Type defaults; slightly tight tracking like SF.
private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double) = TextStyle(
    fontFamily = Inter,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = tracking.sp,
    // Tabular figures: digits all the same width, so amounts line up and don't jitter.
    fontFeatureSettings = "tnum",
)

private val OwedType = Typography(
    displayLarge = style(48, 54, FontWeight.Bold, -1.0),
    displayMedium = style(40, 46, FontWeight.Bold, -0.8),
    displaySmall = style(34, 41, FontWeight.Bold, -0.6),   // Large Title
    headlineSmall = style(24, 30, FontWeight.Bold, -0.4),
    titleLarge = style(22, 28, FontWeight.Bold, -0.4),     // Title 2
    titleMedium = style(17, 22, FontWeight.SemiBold, -0.3), // Headline
    titleSmall = style(15, 20, FontWeight.SemiBold, -0.2),
    bodyLarge = style(17, 22, FontWeight.Normal, -0.3),    // Body
    bodyMedium = style(15, 20, FontWeight.Normal, -0.2),   // Subheadline
    bodySmall = style(13, 18, FontWeight.Normal, -0.1),
    labelLarge = style(15, 20, FontWeight.Medium, -0.2),
    labelMedium = style(13, 18, FontWeight.Normal, -0.1),  // Footnote
    labelSmall = style(11, 13, FontWeight.Medium, 0.0),    // Caption 2
)

@Composable
fun OwedTheme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DarkOwed else LightOwed
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.blue,
        onPrimary = Color.White,
        secondary = c.blue,
        background = c.bg,
        onBackground = c.label,
        surface = c.card,
        onSurface = c.label,
        onSurfaceVariant = c.secondary,
        surfaceContainerLowest = c.card,
        surfaceContainerLow = c.card,
        surfaceContainer = c.card,
        surfaceContainerHigh = c.card,
        surfaceContainerHighest = c.card,
        error = c.red,
        outline = c.separator,
        outlineVariant = c.separator,
    )
    MaterialTheme(colorScheme = scheme, typography = OwedType) {
        CompositionLocalProvider(
            LocalOwed provides c,
            LocalContentColor provides c.label,
            // Soft glow + press-in on every tap, instead of Material ripples
            LocalIndication provides remember(c) { GlowIndication(c.glow, c.wash) },
        ) {
            content()
        }
    }
}
