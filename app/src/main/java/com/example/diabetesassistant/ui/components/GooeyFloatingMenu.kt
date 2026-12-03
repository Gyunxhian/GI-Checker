package com.example.diabetesassistant.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as LucideR
import com.example.diabetesassistant.ui.theme.HealthPalette
import kotlin.math.roundToInt

/**
 * 右下角常驻唯一识别入口：纯图标液态气泡粘连展开组件（Gooey / Metaball Effect）
 * - 默认收起：右下角单颗圆形森绿按钮，仅含纯相机图标，零文字标签；
 * - 展开态：垂直正上方平滑液态桥接弹出一颗纯相册按钮（采用 minSdk 34+ 原生 RenderEffect 模糊+Alpha阈值融球滤镜）；
 * - 点击相册按钮直达多图选图识别，点击相机按钮进入多图拍摄暂存台。
 */
@Composable
fun GooeyFloatingMenu(
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onDismiss: () -> Unit,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val springSpec = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = Spring.StiffnessMediumLow,
    )
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = springSpec,
        label = "gooeyProgress",
    )

    val brandColor = HealthPalette.brandGreen()
    val iconTint = Color.White

    // 原生 RenderEffect 高斯模糊 + Alpha 对比阈值（使用 DECAL 避免边缘截断溢出），仅在展开过渡阶段激活融球滤镜
    val metaballRenderEffect = remember {
        val blur = RenderEffect.createBlurEffect(20f, 20f, Shader.TileMode.DECAL)
        val thresholdMatrix = ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 26f, -12.5f * 255f,
            )
        )
        val alphaThreshold = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(thresholdMatrix))
        RenderEffect.createChainEffect(alphaThreshold, blur).asComposeRenderEffect()
    }

    // 主按钮到正上方相册按钮的纯垂直位移（居中对齐 58dp 相机球正上方）
    val offsetX by animateDpAsState(
        targetValue = if (expanded) (-3).dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "galleryOffsetX",
    )
    val offsetY by animateDpAsState(
        targetValue = if (expanded) (-74).dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = Spring.StiffnessMediumLow),
        label = "galleryOffsetY",
    )

    Box(modifier = modifier.fillMaxSize()) {
        // 展开态外部轻触收起遮罩
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        // 右下角垂直向上展开容器（留足上下安全裕度避免 RenderEffect 模糊裁切）
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 6.dp, bottom = 2.dp)
                .width(84.dp)
                .height(172.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            // 1. 底层液态融球形变层（仅展开形变时启用 RenderEffect，静止态绘制绝对锐利圆形）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        renderEffect = if (progress > 0.01f) metaballRenderEffect else null
                        clip = false
                    }
                    .padding(12.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                // 相册融球体
                if (progress > 0.02f) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(offsetX.roundToPx(), offsetY.roundToPx()) }
                            .size(52.dp)
                            .scale(0.65f + 0.35f * progress)
                            .background(brandColor, CircleShape),
                    )
                }

                // 中间瞬态连接液桥（增强粘连拉丝感）
                if (progress in 0.08f..0.85f) {
                    val bridgeFactor = kotlin.math.sin(progress * Math.PI).toFloat()
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (offsetX * 0.52f).roundToPx(),
                                    (offsetY * 0.52f).roundToPx(),
                                )
                            }
                            .size(34.dp * bridgeFactor)
                            .background(brandColor, CircleShape),
                    )
                }

                // 主相机融球体
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .background(brandColor, CircleShape),
                )
            }

            // 2. 顶层锐利矢量图标交互层（与底层 12dp 内边距完全对齐，绝对清晰可点、纯图标零文字）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                if (progress > 0.15f) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(offsetX.roundToPx(), offsetY.roundToPx()) }
                            .size(52.dp)
                            .clip(CircleShape)
                            .clickable {
                                onDismiss()
                                onGalleryClick()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_image),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer { alpha = progress.coerceIn(0f, 1f) },
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (!expanded) {
                                onToggleExpand()
                            } else {
                                onDismiss()
                                onCameraClick()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_camera),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
