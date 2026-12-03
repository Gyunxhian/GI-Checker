package com.example.diabetesassistant.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.example.diabetesassistant.domain.usecase.VisionAnalysisStage
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.example.diabetesassistant.ui.theme.tabular
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private class BoidParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val radius: Float,
    val alpha: Float,
    val seed: Float,
)

/**
 * 全屏背景变暗磨砂 Overlay 加载遮罩：两阶段散点模拟鱼群动画 (Boids Schooling Simulation)
 * 彻底替代传统旋转转圈与独立跳转加载页，在原界面之上以暗色变暗遮罩聚焦呈递：
 * - Stage 1（定位与框选）：散点鱼群呈宽幅多环游弋巡航态；
 * - Stage 2（裁切聚焦精算）：鱼群平滑汇聚成同向高速流线编队。
 */
@Composable
fun BoidsLoadingOverlay(
    visible: Boolean,
    stage: VisionAnalysisStage,
    error: String? = null,
    onRetry: () -> Unit = {},
    onCancel: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}, // 吞掉背景点击防止误触底页
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.86f),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF14171A).copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color(0xFF2B3330)),
                shadowElevation = 16.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (error != null) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_circle_alert),
                            contentDescription = null,
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "餐盘识别暂时受阻",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF8FAFC),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onCancel,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFF334155)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("取消", color = Color(0xFFCBD5E1))
                            }
                            Button(
                                onClick = onRetry,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HealthPalette.Accent,
                                    contentColor = Color(0xFF052E1C),
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(painterResource(LucideR.drawable.lucide_ic_refresh_cw), contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("重新识别", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        // 两阶段 Boids 粒子鱼群模拟画布（无任何转圈组件）
                        BoidsFishSchoolCanvas(
                            stage = stage,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                        )

                        Spacer(Modifier.height(14.dp))

                        val stageBadgeText = if (stage == VisionAnalysisStage.STAGE_1_DETECT_AND_CROP) {
                            "PHASE 1 / 2 · 定位分区"
                        } else {
                            "PHASE 2 / 2 · 主食精算"
                        }
                        val headlineText = if (stage == VisionAnalysisStage.STAGE_1_DETECT_AND_CROP) {
                            "正在感知餐具比例与菜品分区"
                        } else {
                            "已裁切锁定菜品，正在精算负荷与 ΔG"
                        }
                        val subText = if (stage == VisionAnalysisStage.STAGE_1_DETECT_AND_CROP) {
                            "识别饭碗/筷子尺度 · 划分主食、蛋白与蔬菜区域"
                        } else {
                            "聚焦粉面饭等高升糖碳水 · 推演餐后波动区间"
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF1B6B46).copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = stageBadgeText,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = Color(0xFF6EE7B7),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = headlineText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF8FAFC),
                            textAlign = TextAlign.Center,
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = subText,
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8),
                            textAlign = TextAlign.Center,
                        )

                        Spacer(Modifier.height(12.dp))

                        TextButton(onClick = onCancel) {
                            Text(
                                text = "取消",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoidsFishSchoolCanvas(
    stage: VisionAnalysisStage,
    modifier: Modifier = Modifier,
) {
    val particles = remember {
        val rng = Random(202612)
        List(68) { idx ->
            val angle = rng.nextFloat() * (2f * PI.toFloat())
            val dist = 0.15f + rng.nextFloat() * 0.30f
            BoidParticle(
                x = 0.5f + cos(angle) * dist,
                y = 0.5f + sin(angle) * dist * 0.7f,
                vx = -sin(angle) * 0.004f,
                vy = cos(angle) * 0.004f,
                radius = 2.0f + (idx % 4) * 1.05f,
                alpha = 0.42f + (idx % 5) * 0.13f,
                seed = rng.nextFloat() * 6.28f,
            )
        }
    }

    var frameTimeNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameTimeNanos = it }
        }
    }

    Canvas(modifier = modifier) {
        val t = (frameTimeNanos / 1_000_000_000f)
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 克制森绿中心微光背景
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1B6B46).copy(alpha = if (stage == VisionAnalysisStage.STAGE_2_ESTIMATE_AND_PREDICT) 0.28f else 0.18f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = minOf(w, h) * 0.65f,
            ),
            center = Offset(w * 0.5f, h * 0.5f),
            radius = minOf(w, h) * 0.65f,
        )

        val isStage2 = stage == VisionAnalysisStage.STAGE_2_ESTIMATE_AND_PREDICT

        // 更新每个粒子鱼的 Boids 物理规则（分离、对齐、凝聚 + 阶段流场引导）
        val n = particles.size
        for (i in 0 until n) {
            val p = particles[i]
            var sepX = 0f; var sepY = 0f
            var aliX = 0f; var aliY = 0f
            var cohX = 0f; var cohY = 0f
            var neighbors = 0

            val neighborRadius = if (isStage2) 0.16f else 0.13f
            val sepRadius = 0.045f

            for (j in 0 until n) {
                if (i == j) continue
                val q = particles[j]
                val dx = q.x - p.x
                val dy = q.y - p.y
                val dist = hypot(dx, dy)
                if (dist in 0.0001f..neighborRadius) {
                    aliX += q.vx
                    aliY += q.vy
                    cohX += q.x
                    cohY += q.y
                    neighbors++
                    if (dist < sepRadius) {
                        sepX -= dx / dist
                        sepY -= dy / dist
                    }
                }
            }

            if (neighbors > 0) {
                aliX /= neighbors
                aliY /= neighbors
                cohX = (cohX / neighbors) - p.x
                cohY = (cohY / neighbors) - p.y

                p.vx += sepX * 0.00042f + aliX * (if (isStage2) 0.065f else 0.04f) + cohX * 0.0032f
                p.vy += sepY * 0.00042f + aliY * (if (isStage2) 0.065f else 0.04f) + cohY * 0.0032f
            }

            // 阶段专属吸引子流场
            if (!isStage2) {
                // Stage 1：双环巡航探索餐盘多区域
                val orbitAngle = t * 0.85f + p.seed * 0.35f
                val targetX = 0.5f + cos(orbitAngle) * 0.28f
                val targetY = 0.5f + sin(orbitAngle * 1.3f) * 0.22f
                p.vx += (targetX - p.x) * 0.0045f
                p.vy += (targetY - p.y) * 0.0045f
            } else {
                // Stage 2：快速同向汇聚为紧致高速流线鱼群
                val streamAngle = t * 1.65f
                val targetX = 0.5f + cos(streamAngle) * 0.22f
                val targetY = 0.5f + sin(streamAngle) * 0.14f
                val toCenterDx = targetX - p.x
                val toCenterDy = targetY - p.y
                // 切向冲量 + 向心汇聚
                p.vx += toCenterDx * 0.0075f - toCenterDy * 0.0048f
                p.vy += toCenterDy * 0.0075f + toCenterDx * 0.0048f
            }

            // 速度归一化钳位
            val speed = hypot(p.vx, p.vy).coerceAtLeast(0.0001f)
            val maxSpeed = if (isStage2) 0.0115f else 0.0072f
            val minSpeed = if (isStage2) 0.0050f else 0.0028f
            val targetSpeed = speed.coerceIn(minSpeed, maxSpeed)
            p.vx = (p.vx / speed) * targetSpeed
            p.vy = (p.vy / speed) * targetSpeed

            p.x = (p.x + p.vx).coerceIn(0.08f, 0.92f)
            p.y = (p.y + p.vy).coerceIn(0.10f, 0.90f)

            val px = p.x * w
            val py = p.y * h
            val tailScale = if (isStage2) 2.8f else 1.8f
            val tailX = px - (p.vx / targetSpeed) * p.radius * tailScale * 2.2f
            val tailY = py - (p.vy / targetSpeed) * p.radius * tailScale * 2.2f

            val baseColor = if (isStage2) Color(0xFF34D399) else Color(0xFF6EE7B7)

            // 鱼尾轨迹线
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(baseColor.copy(alpha = 0f), baseColor.copy(alpha = p.alpha * 0.75f)),
                    start = Offset(tailX, tailY),
                    end = Offset(px, py),
                ),
                start = Offset(tailX, tailY),
                end = Offset(px, py),
                strokeWidth = p.radius * 1.15f,
                cap = StrokeCap.Round,
            )
            // 鱼头光点
            drawCircle(
                color = Color.White.copy(alpha = (p.alpha * 0.9f).coerceAtMost(1f)),
                radius = p.radius * 0.85f,
                center = Offset(px, py),
            )
        }
    }
}
