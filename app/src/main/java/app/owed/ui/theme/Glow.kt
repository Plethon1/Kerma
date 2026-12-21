package app.owed.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * The app's touch feedback, used by every tappable thing instead of Material ripples:
 * a soft light that blooms from the finger, a faint wash over the whole item,
 * and a gentle press-in for buttons and cards (not for full-width list rows, like iOS).
 */
class GlowIndication(private val glow: Color, private val wash: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = GlowNode(interactionSource, glow, wash)
    override fun equals(other: Any?) = other is GlowIndication && other.glow == glow && other.wash == wash
    override fun hashCode() = 31 * glow.hashCode() + wash.hashCode()
}

private val Soft = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private class GlowNode(
    private val source: InteractionSource,
    private val glow: Color,
    private val wash: Color,
) : Modifier.Node(), DrawModifierNode {
    private val level = Animatable(0f)
    private var at: Offset? = null

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { i ->
                when (i) {
                    is PressInteraction.Press -> {
                        at = i.pressPosition
                        launch { level.animateTo(1f, tween(110, easing = Soft)) { invalidateDraw() } }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel ->
                        launch { level.animateTo(0f, tween(420, easing = Soft)) { invalidateDraw() } }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val a = level.value
        if (a <= 0f) {
            drawContent()
            return
        }
        val w = size.width.toDp().value
        val h = size.height.toDp().value
        // Press-in: buttons a little more, cards a little, full-width rows not at all
        val depth = when {
            w > 280f && h < 110f -> 0f
            w < 160f && h < 90f -> 0.045f
            else -> 0.016f
        }
        val s = 1f - depth * a
        if (s < 1f) scale(s) { this@draw.drawContent() } else drawContent()

        clipRect {
            drawRect(wash.copy(alpha = wash.alpha * a))
            val c = at ?: center
            val r = maxOf(size.width, size.height) * 0.8f
            drawCircle(
                Brush.radialGradient(listOf(glow.copy(alpha = glow.alpha * a), Color.Transparent), center = c, radius = r),
                radius = r,
                center = c,
            )
        }
    }
}
