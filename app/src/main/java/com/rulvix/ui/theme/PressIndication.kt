package com.rulvix.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Press feedback for every `clickable` that keeps the default indication: a soft highlight, plus a small
 * spring shrink on button and card sized targets. Large surfaces are never scaled.
 */
data class PressIndication(private val reduceMotion: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressNode(interactionSource, reduceMotion)
}

private class PressNode(
    private val source: InteractionSource,
    private val reduceMotion: Boolean,
) : Modifier.Node(), DrawModifierNode {
    private val progress = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            var presses = 0
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses++
                    is PressInteraction.Release, is PressInteraction.Cancel -> presses--
                    else -> return@collect
                }
                val target = if (presses > 0) 1f else 0f
                launch { progress.animateTo(target, spring(dampingRatio = 0.6f, stiffness = 700f)) }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val p = progress.value
        val small = size.width < 320.dp.toPx() && size.height < 280.dp.toPx()
        if (small && !reduceMotion) {
            scale(1f - 0.04f * p) { this@draw.drawContent() }
        } else {
            drawContent()
        }
        if (p > 0f) drawRect(Color.White, alpha = (0.08f * p).coerceIn(0f, 1f))
    }
}
