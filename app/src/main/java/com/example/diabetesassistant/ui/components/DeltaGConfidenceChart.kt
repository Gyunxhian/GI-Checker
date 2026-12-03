package com.example.diabetesassistant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.diabetesassistant.domain.algorithm.BloodSugarPoint
import com.example.diabetesassistant.domain.algorithm.EstimateConfidence
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.example.diabetesassistant.ui.theme.LocalIsDarkTheme
import com.example.diabetesassistant.ui.theme.tabular

/**
 * 临床极简 ΔG 增量趋势与置信区间交互曲线图：
 * - 支持半透明 [deltaGLower, deltaGUpper] 置信阴影带；
 * - 水平虚线标定参考增量阈值（+2.0 / +4.0 mmol/L）；
 * - 峰值胶囊气泡标点 + 手指水平拖拽 Scrub 读取任意分钟详情；
 * - 若用户填写了可选餐前基准 preMealBg，副行实时呈现绝对血糖参考区间。
 */
@Composable
fun DeltaGConfidenceChart(
    points: List<BloodSugarPoint>,
    confidence: EstimateConfidence,
    preMealBgOptional: Float?,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return

    var scrubbedIndex by remember(points) { mutableStateOf<Int?>(null) }

    val peakPoint = remember(points) {
        points.maxByOrNull { it.deltaG } ?: points.first()
    }
    val activePoint = scrubbedIndex?.let { idx -> points.getOrNull(idx) } ?: peakPoint

    val isDark = LocalIsDarkTheme.current
    val brandGreen = HealthPalette.brandGreen()
    val axisColor = HealthPalette.textMuted().toArgb()
    val textPrimary = HealthPalette.textPrimary()
    val textSecondary = HealthPalette.textSecondary()

    Column(modifier = modifier.fillMaxWidth()) {
        // 顶部结论先行摘要行 + 等宽读数
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "+%.1f".format(activePoint.deltaG),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = brandGreen,
                    style = MaterialTheme.typography.displaySmall.tabular(),
                )
                Text(
                    text = "mmol/L",
                    fontSize = 11.sp,
                    color = textSecondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(HealthPalette.chipSurface().copy(alpha = 0.92f))
                    .border(
                        width = 0.75.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.18f else 0.85f),
                                Color.Transparent,
                            )
                        ),
                        shape = RoundedCornerShape(999.dp),
                    ),
            ) {
                Text(
                    text = "${confidence.label} · ${activePoint.minute} 分 [+%.1f~+%.1f]".format(
                        activePoint.deltaGLower,
                        activePoint.deltaGUpper,
                    ),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    maxLines = 1,
                )
            }
        }

        if (preMealBgOptional != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = "叠加餐前血糖 %.1f → 参考 %.1f mmol/L（区间 %.1f~%.1f）".format(
                    preMealBgOptional,
                    preMealBgOptional + activePoint.deltaG,
                    preMealBgOptional + activePoint.deltaGLower,
                    preMealBgOptional + activePoint.deltaGUpper,
                ),
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = textSecondary,
            )
        }

        Spacer(Modifier.height(10.dp))

        val maxDeltaY = remember(points) {
            val rawMax = points.maxOfOrNull { maxOf(it.deltaGUpper, it.deltaG) } ?: 3.0f
            (rawMax * 1.18f).coerceAtLeast(3.2f)
        }

        // Oripova 风格微光渐变磨砂曲线画布容器
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                Color(0xFF102B20).copy(alpha = 0.72f),
                                Color(0xFF14181C).copy(alpha = 0.45f),
                            )
                        } else {
                            listOf(
                                Color(0xFFE7F4ED).copy(alpha = 0.85f),
                                Color(0xFFF6FAF8).copy(alpha = 0.55f),
                            )
                        }
                    )
                )
                .border(
                    width = 0.8.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.16f else 0.90f),
                            brandGreen.copy(alpha = 0.14f),
                            Color.Transparent,
                        )
                    ),
                    shape = RoundedCornerShape(18.dp),
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val padLeft = 34.dp.toPx()
                            val padRight = 8.dp.toPx()
                            val chartW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                            val relX = ((offset.x - padLeft) / chartW).coerceIn(0f, 1f)
                            scrubbedIndex = (relX * (points.size - 1)).toInt().coerceIn(0, points.lastIndex)
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragEnd = { scrubbedIndex = null },
                            onDragCancel = { scrubbedIndex = null },
                        ) { change, _ ->
                            val padLeft = 34.dp.toPx()
                            val padRight = 8.dp.toPx()
                            val chartW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                            val relX = ((change.position.x - padLeft) / chartW).coerceIn(0f, 1f)
                            scrubbedIndex = (relX * (points.size - 1)).toInt().coerceIn(0, points.lastIndex)
                        }
                    },
            ) {
                val padLeft = 34.dp.toPx()
                val padBottom = 22.dp.toPx()
                val padTop = 10.dp.toPx()
                val padRight = 8.dp.toPx()
                val chartW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                val toX: (Int) -> Float = { minute -> padLeft + (minute / 239f) * chartW }
                val toY: (Float) -> Float = { dg -> padTop + ((maxDeltaY - dg) / maxDeltaY) * chartH }

                val labelPaint = android.graphics.Paint().apply {
                    color = axisColor
                    textSize = 23f
                    isAntiAlias = true
                }

                // 水平虚线目标刻度 (+2.0, +4.0)
                listOf(2.0f, 4.0f).forEach { threshold ->
                    if (threshold <= maxDeltaY) {
                        val y = toY(threshold)
                        drawLine(
                            color = Color(0xFF94A3B8).copy(alpha = 0.28f),
                            start = Offset(padLeft, y),
                            end = Offset(padLeft + chartW, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f),
                        )
                        drawContext.canvas.nativeCanvas.drawText("+%.0f".format(threshold), 2f, y + 6f, labelPaint)
                    }
                }
                drawContext.canvas.nativeCanvas.drawText("+0", 6f, toY(0f) + 4f, labelPaint)

                if (points.size >= 2) {
                    // 1. 半透明置信区间阴影带 [deltaGLower, deltaGUpper]
                    val envelopePath = Path()
                    points.forEachIndexed { idx, pt ->
                        val x = toX(pt.minute)
                        val y = toY(pt.deltaGUpper)
                        if (idx == 0) envelopePath.moveTo(x, y) else envelopePath.lineTo(x, y)
                    }
                    for (idx in points.indices.reversed()) {
                        val pt = points[idx]
                        envelopePath.lineTo(toX(pt.minute), toY(pt.deltaGLower))
                    }
                    envelopePath.close()

                    drawPath(
                        path = envelopePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                brandGreen.copy(alpha = 0.24f),
                                brandGreen.copy(alpha = 0.04f),
                            ),
                            startY = padTop,
                            endY = padTop + chartH,
                        ),
                    )

                    // 2. 平滑发光主曲线 + 下方渐变辉光填充
                    val mainPath = Path()
                    val areaPath = Path()
                    val mappedPts = points.map { Offset(toX(it.minute), toY(it.deltaG)) }
                    mainPath.moveTo(mappedPts.first().x, mappedPts.first().y)
                    areaPath.moveTo(mappedPts.first().x, padTop + chartH)
                    areaPath.lineTo(mappedPts.first().x, mappedPts.first().y)

                    for (i in 1 until mappedPts.size) {
                        val prev = mappedPts[i - 1]
                        val curr = mappedPts[i]
                        val cx = (prev.x + curr.x) / 2f
                        mainPath.cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
                        areaPath.cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
                    }
                    areaPath.lineTo(mappedPts.last().x, padTop + chartH)
                    areaPath.close()

                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                brandGreen.copy(alpha = 0.20f),
                                Color.Transparent,
                            ),
                            startY = padTop,
                            endY = padTop + chartH,
                        ),
                    )

                    // 柔焦外晕光描边
                    drawPath(
                        path = mainPath,
                        color = brandGreen.copy(alpha = 0.24f),
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                    )
                    // 锐利渐变高光曲线
                    drawPath(
                        path = mainPath,
                        brush = Brush.horizontalGradient(
                            colors = if (isDark) {
                                listOf(Color(0xFF10B981), Color(0xFF6EE7B7), Color(0xFF34D399))
                            } else {
                                listOf(Color(0xFF145337), Color(0xFF1E8E5A), Color(0xFF10B981))
                            }
                        ),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                // 3. 游标/峰值垂直准心与多环反光光晕点
                val focusX = toX(activePoint.minute)
                val focusY = toY(activePoint.deltaG)
                drawLine(
                    color = brandGreen.copy(alpha = 0.48f),
                    start = Offset(focusX, padTop),
                    end = Offset(focusX, padTop + chartH),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                )
                drawCircle(
                    color = brandGreen.copy(alpha = 0.24f),
                    radius = 10.dp.toPx(),
                    center = Offset(focusX, focusY),
                )
                drawCircle(
                    color = brandGreen,
                    radius = 5.2.dp.toPx(),
                    center = Offset(focusX, focusY),
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.4.dp.toPx(),
                    center = Offset(focusX, focusY),
                )

                // 4. X 轴时间刻度 (0, 60, 120, 180, 240 分)
                listOf(0, 60, 120, 180, 239).forEach { min ->
                    val displayMin = if (min == 239) 240 else min
                    val x = toX(min)
                    val offsetText = if (min == 239) -40f else if (min == 0) 0f else -16f
                    drawContext.canvas.nativeCanvas.drawText("${displayMin}分", x + offsetText, size.height - 2f, labelPaint)
                }
            }
        }
    }
}
