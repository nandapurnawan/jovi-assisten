package com.jovi.assistant.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jovi.assistant.ui.theme.JoviColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DynamicGlowWave(
    isListening: Boolean,
    isThinking: Boolean = false,
    audioAmplitude: Float = 0f,
    modifier: Modifier = Modifier,
    height: Dp = 110.dp
) {
    val transition = rememberInfiniteTransition(label = "joviWave")
    val phase by transition.animateFloat(0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(if (isListening) 1600 else 3200, easing = LinearEasing), RepeatMode.Restart),
        label = "phase")
    val energy by animateFloatAsState(
        when { isListening -> .55f + audioAmplitude.coerceIn(0f, 1f) * .45f; isThinking -> .45f; else -> .14f },
        tween(220, easing = FastOutSlowInEasing), label = "energy"
    )
    Canvas(modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height
        val radius = w * (.45f + energy * .28f)
        drawCircle(Brush.radialGradient(
            listOf(JoviColors.ElectricBlue.copy(.42f * energy), JoviColors.NeonViolet.copy(.24f * energy), Color.Transparent),
            Offset(w / 2, h * 1.05f), radius
        ), radius, Offset(w / 2, h * 1.05f), blendMode = BlendMode.Screen)
        repeat(3) { layer ->
            val path = Path()
            val baseline = h * (.74f + layer * .04f)
            val amp = h * (.45f - layer * .08f) * energy
            for (i in 0..72) {
                val t = i / 72f
                val x = t * w
                val envelope = sin(t * PI).toFloat()
                val y = baseline - sin(t * (2 + layer * .8f) * 2 * PI + phase + layer).toFloat() * envelope * amp
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Brush.horizontalGradient(listOf(Color.Transparent, JoviColors.CyanAura, JoviColors.NeonViolet, JoviColors.OriginMagenta, Color.Transparent)),
                style = Stroke((4 - layer).dp.toPx(), cap = StrokeCap.Round),
                alpha = (.82f - layer * .12f) * energy, blendMode = BlendMode.Screen)
        }
    }
}

@Composable
fun JoviOrbIndicator(isActive: Boolean, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val transition = rememberInfiniteTransition(label = "joviOrb")
    val pulse by transition.animateFloat(.9f, if (isActive) 1.15f else 1f,
        infiniteRepeatable(tween(if (isActive) 900 else 2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse")
    val drift by transition.animateFloat(0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
        label = "drift")
    Box(modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2
            val center = Offset(this.size.width / 2, this.size.height / 2)
            drawCircle(Brush.radialGradient(listOf(JoviColors.ElectricBlue.copy(.55f), JoviColors.NeonViolet.copy(.25f), Color.Transparent), center, radius * pulse * 1.2f),
                radius * pulse * 1.2f, center)
            val highlight = Offset(center.x + cos(drift) * radius * .25f, center.y + sin(drift) * radius * .25f)
            drawCircle(Brush.radialGradient(listOf(Color.White, JoviColors.CyanAura, JoviColors.ElectricBlue, JoviColors.NeonViolet), highlight, radius),
                radius * .72f, center)
        }
    }
}
