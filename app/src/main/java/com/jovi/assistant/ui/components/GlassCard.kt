package com.jovi.assistant.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jovi.assistant.ui.theme.JoviColors

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    contentPadding: PaddingValues = PaddingValues(18.dp),
    glowAccent: Color = JoviColors.ElectricBlue,
    secondaryGlowAccent: Color = JoviColors.NeonViolet,
    blurRadiusDp: Float = 24f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && onClick != null) .975f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow), label = "glassScale")
    val border = remember(glowAccent, secondaryGlowAccent) {
        Brush.linearGradient(listOf(glowAccent.copy(.65f), Color.White.copy(.22f), secondaryGlowAccent.copy(.65f)))
    }
    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).then(
        if (onClick != null) Modifier.clickable(source, indication = ripple(color = glowAccent.copy(.35f)), onClick = onClick) else Modifier
    )) {
        Box(Modifier.matchParentSize().graphicsLayer {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                renderEffect = RenderEffect.createBlurEffect(blurRadiusDp, blurRadiusDp, Shader.TileMode.CLAMP).asComposeRenderEffect()
            }
        }.background(JoviColors.GlassDarkBackdrop).background(
            Brush.verticalGradient(listOf(Color.White.copy(.14f), glowAccent.copy(.06f), JoviColors.ObsidianElevated.copy(.72f)))
        ))
        Box(Modifier.matchParentSize().border(1.1.dp, border, shape))
        Box(Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun GlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = JoviColors.ElectricBlue,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .94f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "pillScale")
    Row(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(accentColor.copy(.24f), JoviColors.NeonViolet.copy(.18f))))
            .border(1.dp, Brush.horizontalGradient(listOf(accentColor.copy(.7f), Color.White.copy(.25f))), CircleShape)
            .clickable(source, indication = ripple(color = accentColor.copy(.4f)), onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
fun GlassIconBadge(modifier: Modifier = Modifier, size: Dp = 40.dp, accentColor: Color = JoviColors.ElectricBlue, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(listOf(accentColor.copy(.28f), accentColor.copy(.08f))))
            .border(1.dp, accentColor.copy(.45f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
        content = content
    )
}
