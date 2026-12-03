package com.example.diabetesassistant.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.example.diabetesassistant.ui.theme.LocalIsDarkTheme

/**
 * 临床极简中性画布 × 克制植物森绿局部点缀微光背景
 * 参考 Ultrahuman 在中性底色右上角与顶部融入克制的森绿径向极光晕染，
 * 保留品牌绿色调性的同时确保前景数字与曲线对比度锐利清晰。
 */
@Composable
fun AmbientGlowBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "focalEmeraldAura")

    val phaseA by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auraPhaseA",
    )

    val isDark = LocalIsDarkTheme.current
    val canvasBg = HealthPalette.canvasBackground(isDark)
    val auraPrimary = HealthPalette.auraMint(isDark)
    val auraSecondary = HealthPalette.auraLavender(isDark)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasW = size.width
            val canvasH = size.height

            // 顶部右侧柔和植物森绿呼吸径向光晕 (Focal Emerald Aura)
            val focalCenter = Offset(
                x = canvasW * (0.82f - phaseA * 0.14f),
                y = canvasH * (0.06f + phaseA * 0.05f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auraPrimary.copy(alpha = auraPrimary.alpha * 1.35f),
                        auraPrimary.copy(alpha = auraPrimary.alpha * 0.42f),
                        Color.Transparent,
                    ),
                    center = focalCenter,
                    radius = canvasW * 0.80f,
                ),
                center = focalCenter,
                radius = canvasW * 0.80f,
            )

            // 底部左侧温和光韵呼应
            val secondaryCenter = Offset(
                x = canvasW * (0.14f + phaseA * 0.09f),
                y = canvasH * 0.86f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auraSecondary.copy(alpha = auraSecondary.alpha * 1.2f),
                        Color.Transparent,
                    ),
                    center = secondaryCenter,
                    radius = canvasW * 0.62f,
                ),
                center = secondaryCenter,
                radius = canvasW * 0.62f,
            )
        }

        content()
    }
}
