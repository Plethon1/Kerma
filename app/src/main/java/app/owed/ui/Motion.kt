package app.owed.ui

import androidx.compose.runtime.key
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import kotlin.math.abs

// Small motions with one job each (0.1–0.4 s): they confirm what happened and follow the finger.
// Compose follows Android's "Remove animations" setting, so all of these switch off with it.

/** Selection hop: a quick lift when something becomes the chosen one. */
fun Modifier.hop(selected: Boolean): Modifier = composed {
    val y = remember { Animatable(0f) }
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        if (!seen) { seen = true; return@LaunchedEffect }
        if (selected) {
            y.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
            y.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 650f))
        }
    }
    graphicsLayer {
        translationY = -y.value * 3.dp.toPx()
        val s = 1f + y.value * 0.06f
        scaleX = s; scaleY = s
    }
}

/** Lift and tilt: leans a little while pressed (arrows on the quick tiles). */
fun Modifier.tilt(pressed: Boolean, degrees: Float = -14f): Modifier = composed {
    val r by animateFloatAsState(if (pressed) degrees else 0f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "tilt")
    graphicsLayer { rotationZ = r }
}

/** Provided by [ListRow]: changes on every tap, so a [Chevron] inside it can relay. */
val LocalRelay = compositionLocalOf { 0 }

/**
 * Arrow relay: on each change of [trigger] the icon slides out in its direction and
 * slides back in from the other side.
 */
@Composable
fun RelayIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    trigger: Int = LocalRelay.current,
    dirX: Float = 1f,
    dirY: Float = 0f,
    distance: Dp = 10.dp,
    contentDescription: String? = null,
) {
    val p = remember { Animatable(0f) }
    var last by remember { mutableIntStateOf(trigger) }
    LaunchedEffect(trigger) {
        if (trigger == last) return@LaunchedEffect
        last = trigger
        p.animateTo(1f, tween(130, easing = FastOutLinearInEasing))
        p.snapTo(-1f)
        p.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 520f))
    }
    Icon(
        icon, contentDescription, tint = tint,
        modifier = modifier.graphicsLayer {
            val d = distance.toPx()
            translationX = p.value * d * dirX
            translationY = p.value * d * dirY
            alpha = 1f - abs(p.value) * 0.85f
        },
    )
}

/** The › at the end of a row; relays when its [ListRow] is tapped. */
@Composable
fun Chevron(tint: Color, modifier: Modifier = Modifier) {
    RelayIcon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, tint, modifier)
}

/** Counts open sheets, so the + buttons can turn into × while one is open. */
object SheetTracker {
    var open by mutableIntStateOf(0)
}

@Composable
fun TrackSheetOpen() {
    DisposableEffect(Unit) {
        SheetTracker.open++
        onDispose { SheetTracker.open-- }
    }
}

/** Plus to cross: the + turns 45° into × while a sheet is open. */
fun Modifier.plusToCross(): Modifier = composed {
    val r by animateFloatAsState(if (SheetTracker.open > 0) 45f else 0f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "plus")
    graphicsLayer { rotationZ = r }
}

/** A check mark that draws itself in. */
@Composable
fun DrawnCheck(color: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val full = Path().apply {
            moveTo(w * 0.18f, w * 0.54f)
            lineTo(w * 0.42f, w * 0.76f)
            lineTo(w * 0.84f, w * 0.28f)
        }
        val m = PathMeasure().apply { setPath(full, false) }
        val part = Path()
        m.getSegment(0f, m.length * t.value, part, true)
        drawPath(part, color, style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Letter roll: a label that changes rolls the new words up into place. */
@Composable
fun RollingText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    maxLines: Int = 1,
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { it / 2 } + fadeIn(tween(180))) togetherWith
                (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(120))) using SizeTransform(clip = false)
        },
        label = "roll",
        modifier = modifier,
    ) { t ->
        Text(t, style = style, color = color, fontWeight = fontWeight, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

/** Slides content sideways in the direction of travel (+1 = forward, −1 = back), e.g. months. */
@Composable
fun <T> SlideSwitch(target: T, forward: (old: T, new: T) -> Boolean, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            val dir = if (forward(initialState, targetState)) 1 else -1
            (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 420f)) { dir * it / 3 } + fadeIn(tween(160))) togetherWith
                (slideOutHorizontally(tween(140)) { -dir * it / 3 } + fadeOut(tween(110)))
        },
        label = "slide",
        modifier = modifier,
    ) { content(it) }
}

// ---------------------------------------------------------------- more from the motion study

/** Scripts whose letters stand alone, so each can roll by itself (others roll as one word). */
private val SEPARATE_LETTERS = Regex("^[\\p{IsLatin}\\p{IsGreek}\\p{IsCyrillic}\\d\\s\\p{P}]{1,28}$")

/**
 * Letter roll on press: each time [trigger] changes, the letters roll up out of the label one
 * after another and come back up from below. Joined scripts (Arabic, Hindi, CJK) roll as one piece.
 */
@Composable
fun LetterRoll(
    text: String,
    trigger: Int,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    val parts: List<String> = remember(text) { if (SEPARATE_LETTERS.matches(text)) text.map { it.toString() } else listOf(text) }
    Row(modifier.clipToBounds()) {
        parts.forEachIndexed { i, part ->
            val y = remember { Animatable(0f) }
            var last by remember { mutableIntStateOf(trigger) }
            LaunchedEffect(trigger) {
                if (trigger == last) return@LaunchedEffect
                last = trigger
                delay(i * 16L)
                y.animateTo(-1f, tween(120, easing = FastOutLinearInEasing))
                y.snapTo(1f)
                y.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 700f))
            }
            Text(
                part, color = color, style = style, fontWeight = fontWeight, maxLines = 1, softWrap = false,
                modifier = Modifier.graphicsLayer { translationY = y.value * size.height },
            )
        }
    }
}

/**
 * Square fill: a rounded square that fills up from the bottom when checked, then draws its tick;
 * empties downwards when unchecked.
 */
@Composable
fun FillCheck(checked: Boolean, color: Color, outline: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val fill by animateFloatAsState(if (checked) 1f else 0f, tween(if (checked) 240 else 160, easing = FastOutSlowInEasing), label = "fill")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r = CornerRadius(this.size.width * 0.3f)
            val stroke = 1.6.dp.toPx()
            if (fill < 1f) {
                drawRoundRect(outline, cornerRadius = r, style = Stroke(stroke), topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(this.size.width - stroke, this.size.height - stroke))
            }
            if (fill > 0f) {
                clipRect(top = this.size.height * (1f - fill)) { drawRoundRect(color, cornerRadius = r) }
            }
        }
        if (checked) DrawnCheck(Color.White, size * 0.78f)
    }
}

/**
 * Tracing line: when [active], an accent line draws itself along the bottom of the field
 * (from the start edge), and retracts when it is left.
 */
fun Modifier.traceUnderline(active: Boolean, color: Color, inset: Dp = 16.dp): Modifier = composed {
    val p by animateFloatAsState(if (active) 1f else 0f, tween(if (active) 280 else 180, easing = FastOutSlowInEasing), label = "trace")
    val rtl = LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    drawWithContent {
        drawContent()
        if (p > 0f) {
            val i = inset.toPx()
            val y = size.height - 1.dp.toPx()
            val len = (size.width - 2 * i) * p
            val start = if (rtl) size.width - i else i
            val end = if (rtl) start - len else start + len
            drawLine(color, Offset(start, y), Offset(end, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** Pen underline: a short hand-drawn stroke that writes itself under the chosen item. */
@Composable
fun PenUnderline(visible: Boolean, color: Color, modifier: Modifier = Modifier, width: Dp = 18.dp) {
    val t = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        if (visible) { t.snapTo(0f); t.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) } else t.animateTo(0f, tween(120))
    }
    Canvas(modifier.size(width, 5.dp)) {
        if (t.value <= 0f) return@Canvas
        val w = size.width; val h = size.height
        val stroke = Path().apply {
            moveTo(w * 0.04f, h * 0.70f)
            cubicTo(w * 0.30f, h * 0.15f, w * 0.62f, h * 0.95f, w * 0.96f, h * 0.35f)
        }
        val m = PathMeasure().apply { setPath(stroke, false) }
        val part = Path()
        m.getSegment(0f, m.length * t.value, part, true)
        drawPath(part, color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/**
 * "To sent": on each change of [trigger] the content flies off up and away (like a sent message)
 * and comes back in from below.
 */
fun Modifier.sendAway(trigger: Int): Modifier = composed {
    val p = remember { Animatable(0f) }
    var last by remember { mutableIntStateOf(trigger) }
    LaunchedEffect(trigger) {
        if (trigger == last) return@LaunchedEffect
        last = trigger
        p.animateTo(1f, tween(200, easing = FastOutLinearInEasing))
        p.snapTo(-1f)
        p.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 480f))
    }
    graphicsLayer {
        val d = 12.dp.toPx()
        translationX = if (p.value > 0f) p.value * d else 0f
        translationY = -p.value * d
        alpha = 1f - abs(p.value) * 0.9f
        val s = 1f - abs(p.value) * 0.25f
        scaleX = s; scaleY = s
    }
}

/**
 * Typing roll for amounts: each new digit rises into place as you type, and a digit that
 * changes rolls over (like an odometer). Nothing moves when the amount first appears.
 */
@Composable
fun OdometerText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { first = false }
    Row(modifier) {
        text.forEachIndexed { i, ch ->
            key(i) {
                val rise = remember { Animatable(if (first) 0f else 1f) }
                LaunchedEffect(Unit) { if (rise.value != 0f) rise.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 620f)) }
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(spring(dampingRatio = 0.7f, stiffness = 650f)) { it / 2 } + fadeIn(tween(120))) togetherWith
                            (slideOutVertically(tween(110)) { -it / 2 } + fadeOut(tween(90))) using SizeTransform(clip = false)
                    },
                    label = "digit",
                    modifier = Modifier.graphicsLayer {
                        translationY = rise.value * size.height * 0.6f
                        alpha = 1f - rise.value
                    },
                ) { c -> Text(c.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** True in Simple mode (bigger, fewer choices), provided by the root of the app. */
val LocalSimple = androidx.compose.runtime.compositionLocalOf { false }
