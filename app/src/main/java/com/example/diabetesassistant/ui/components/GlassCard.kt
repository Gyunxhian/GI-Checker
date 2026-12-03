package com.example.diabetesassistant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.example.diabetesassistant.ui.theme.LocalIsDarkTheme

/**
 * 渐变磨砂玻璃质感 Bento 容器 (Specular Frosted Glass Card)
 * 摒弃单调死板的纯色灰边框叠加，采用左上->右下渐变反光高光棱边（Directional Specular Rim）
 * 与柔和微透表层釉面，兼具临床极简留白与玻璃折射反光质感。
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    elevation: Dp = 6.dp,
    containerColor: Color = HealthPalette.cardBackground(),
    borderColor: Color = Color.Transparent,
    specularHighlight: Boolean = true,
    content: @Composable () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val effectiveElevation = if (isDark) 0.dp else elevation
    val shadowAlpha = 0.065f

    // 定向玻璃高光：左上迎光微亮，向右下渐隐至透明，避免闭合硬边框的廉价感
    val specularRimBrush = if (borderColor != Color.Transparent) {
        Brush.linearGradient(
            colors = listOf(
                borderColor.copy(alpha = if (isDark) 0.45f else 0.72f),
                borderColor.copy(alpha = if (isDark) 0.14f else 0.24f),
                Color.Transparent,
            )
        )
    } else {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.16f),
                    Color(0xFF34D399).copy(alpha = 0.06f),
                    Color.Transparent,
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.88f),
                    Color(0xFF1B6B46).copy(alpha = 0.05f),
                    Color.Transparent,
                )
            }
        )
    }

    val surfaceSheenBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.045f),
                Color.Transparent,
                Color(0xFF1B6B46).copy(alpha = 0.03f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.42f),
                Color.Transparent,
                Color(0xFFE6F4EE).copy(alpha = 0.16f),
            )
        }
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = effectiveElevation,
                shape = shape,
                ambientColor = Color(0xFF0E291D).copy(alpha = shadowAlpha),
                spotColor = Color(0xFF0E291D).copy(alpha = shadowAlpha),
                clip = false,
            )
            .clip(shape)
            .background(containerColor)
            .then(
                if (specularHighlight) {
                    Modifier
                        .background(surfaceSheenBrush)
                        .border(width = 0.8.dp, brush = specularRimBrush, shape = shape)
                } else {
                    Modifier
                }
            ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

/**
 * 品牌渐变玻璃质感大卡片 (Hero Gradient Specular Card)
 * 灵感源自高端健康看板（Oripova & Template 3）：以多阶深浅植翠渐变铺底，
 * 叠加左上斜射镜面玻璃反光釉层与同心光弧纹理，大幅提升数据区视觉表现力。
 */
@Composable
fun GradientGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    elevation: Dp = 10.dp,
    gradientColors: List<Color> = if (LocalIsDarkTheme.current) {
        listOf(Color(0xFF0E3D29), Color(0xFF155B3D), Color(0xFF0D2B1E))
    } else {
        listOf(Color(0xFF145236), Color(0xFF1E7B51), Color(0xFF2FA56E))
    },
    showDecorativeArcs: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val effectiveElevation = if (isDark) 4.dp else elevation

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.28f else 0.52f),
            Color(0xFF6EE7B7).copy(alpha = 0.22f),
            Color.Transparent,
        )
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = effectiveElevation,
                shape = shape,
                ambientColor = Color(0xFF0F4C31).copy(alpha = 0.24f),
                spotColor = Color(0xFF0F4C31).copy(alpha = 0.28f),
                clip = false,
            )
            .clip(shape)
            .background(Brush.linearGradient(colors = gradientColors))
            .border(width = 0.9.dp, brush = rimBrush, shape = shape),
    ) {
        // 内部斜向反光釉面 + 同心光弧纹理（对标参考图渐变与玻璃光弧）
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.11f else 0.19f),
                        Color.Transparent,
                        Color.White.copy(alpha = 0.03f),
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width * 0.85f, size.height * 0.9f),
                )
            )
            if (showDecorativeArcs) {
                val arcCenter = Offset(size.width * 0.94f, size.height * 0.16f)
                listOf(0.28f, 0.44f, 0.62f).forEachIndexed { idx, factor ->
                    val r = size.width * factor
                    drawArc(
                        color = Color.White.copy(alpha = (0.10f - idx * 0.025f).coerceAtLeast(0.03f)),
                        startAngle = 95f,
                        sweepAngle = 155f,
                        useCenter = false,
                        topLeft = Offset(arcCenter.x - r, arcCenter.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = 1.1.dp.toPx()),
                    )
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth(), content = content)
    }
}
