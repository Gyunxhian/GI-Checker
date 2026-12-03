package com.example.diabetesassistant.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.example.diabetesassistant.ui.theme.LocalIsDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.composables.icons.lucide.R as LucideR
import com.example.diabetesassistant.ui.theme.tabular
import java.io.File
import com.example.diabetesassistant.camera.AnalysisResultJson
import com.example.diabetesassistant.data.local.entity.FoodRecord
import com.example.diabetesassistant.data.local.preferences.UserPreferencesDataSource
import com.example.diabetesassistant.data.repository.FoodRecordRepository
import com.example.diabetesassistant.R
import com.example.diabetesassistant.ui.components.AmbientGlowBackground
import com.example.diabetesassistant.ui.components.GlassCard
import com.example.diabetesassistant.ui.components.GradientGlassCard
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class MetabolicRiskStatus(val title: String, val badgeColor: Color, val badgeBg: Color) {
    NO_DATA("待记录", Color(0xFF6B7280), Color(0xFFEBEFEB)),
    OPTIMAL("平稳达标", HealthPalette.Dark, HealthPalette.PastelMint),
    ELEVATED("偏高警戒", Color(0xFFE76F51), HealthPalette.PastelButter),
    SPIKE_RISK("高负荷预警", HealthPalette.Danger, HealthPalette.PastelPeach),
}

data class HomeDashboardUiState(
    val todayRecords: List<FoodRecord> = emptyList(),
    val todayCarbIntake: Float = 0f,
    val todayCalories: Float = 0f,
    val todayFiber: Float = 0f,
    val todayMealCount: Int = 0,
    val dailyCarbTarget: Float = 130f,
    val latestRecord: FoodRecord? = null,
    val latestAnalysis: AnalysisResultJson? = null,
    val latestPeakValue: Float = 0f,
    val latestPeakMinute: Int = 0,
    val riskStatus: MetabolicRiskStatus = MetabolicRiskStatus.NO_DATA,
    val aiCoachAdvice: String = "拍摄餐盘，AI 将即刻为您预测餐后血糖波动曲线与重点时段。",
    val recent7DaysTrend: List<Float> = emptyList(),
    val weeklyComplianceRate: Int = 100,
)

@HiltViewModel
class HomeDashboardViewModel @Inject constructor(
    foodRecordRepository: FoodRecordRepository,
    userPreferencesDataSource: UserPreferencesDataSource,
) : ViewModel() {
    private val gson = Gson()

    val uiState: StateFlow<HomeDashboardUiState> = combine(
        foodRecordRepository.observeAll(),
        userPreferencesDataSource.dailyCarbTargetFlow,
    ) { records, target ->
        buildDashboardState(records, target)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeDashboardUiState(),
    )

    private fun buildDashboardState(records: List<FoodRecord>, target: Float): HomeDashboardUiState {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfDay = calendar.timeInMillis
        val todayRecords = records.filter { it.recordDate >= startOfDay }
        val latest = records.firstOrNull()

        var todayCarbs = 0f
        var todayCalories = 0f
        var todayFiber = 0f

        todayRecords.forEach { rec ->
            try {
                val parsed = gson.fromJson(rec.aiJson, AnalysisResultJson::class.java)
                if (parsed != null) {
                    val carbs = parsed.totalCarbIntake
                    todayCarbs += carbs
                    todayCalories += carbs * 4f * 1.8f + 80f
                    todayFiber += carbs * 0.12f
                }
            } catch (_: Exception) {}
        }

        val latestParsed = latest?.let { rec ->
            try {
                gson.fromJson(rec.aiJson, AnalysisResultJson::class.java)
            } catch (_: Exception) {
                null
            }
        }

        val peakVal = latestParsed?.curvePoints?.maxOfOrNull { it.bloodSugar } ?: 0f
        val peakMin = latestParsed?.curvePoints?.maxByOrNull { it.bloodSugar }?.minute ?: 0

        val risk = when {
            records.isEmpty() -> MetabolicRiskStatus.NO_DATA
            peakVal >= 10.0f -> MetabolicRiskStatus.SPIKE_RISK
            peakVal >= 7.8f -> MetabolicRiskStatus.ELEVATED
            else -> MetabolicRiskStatus.OPTIMAL
        }

        val advice = latestParsed?.reminders?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: when (risk) {
                MetabolicRiskStatus.NO_DATA -> "拍摄餐盘，AI 将即刻为您预测餐后血糖波动曲线与吸收峰值。"
                MetabolicRiskStatus.SPIKE_RISK -> "最近一餐升糖较快，建议餐后 30 分钟慢走 15 分钟促进血糖利用。"
                MetabolicRiskStatus.ELEVATED -> "碳水负荷稍偏高，建议下一餐增加绿叶蔬菜与优质蛋白。"
                MetabolicRiskStatus.OPTIMAL -> "上一餐碳水配比合理，升糖曲线平缓，继续保持健康餐盘搭配！"
            }

        // 计算近 7 天每日真实碳水走势 (无数据填 0f，无虚假 mock)
        val trendPoints = mutableListOf<Float>()
        val oneDayMillis = 86400000L
        for (i in 6 downTo 0) {
            val dayStart = startOfDay - i * oneDayMillis
            val dayEnd = dayStart + oneDayMillis
            val dayRecords = records.filter { it.recordDate in dayStart until dayEnd }
            var dayCarbs = 0f
            dayRecords.forEach { r ->
                try {
                    val p = gson.fromJson(r.aiJson, AnalysisResultJson::class.java)
                    dayCarbs += (p?.totalCarbIntake ?: 0f)
                } catch (_: Exception) {}
            }
            trendPoints.add(dayCarbs)
        }

        val totalRecorded = records.size
        val optimalCount = records.count { r ->
            try {
                val p = gson.fromJson(r.aiJson, AnalysisResultJson::class.java)
                val pk = p?.curvePoints?.maxOfOrNull { it.bloodSugar } ?: 0f
                pk < 8.5f
            } catch (_: Exception) {
                true
            }
        }
        val complianceRate = if (totalRecorded > 0) ((optimalCount.toFloat() / totalRecorded) * 100).toInt() else 100

        return HomeDashboardUiState(
            todayRecords = todayRecords,
            todayCarbIntake = todayCarbs,
            todayCalories = todayCalories,
            todayFiber = todayFiber,
            todayMealCount = todayRecords.size,
            dailyCarbTarget = target,
            latestRecord = latest,
            latestAnalysis = latestParsed,
            latestPeakValue = peakVal,
            latestPeakMinute = peakMin,
            riskStatus = risk,
            aiCoachAdvice = advice,
            recent7DaysTrend = trendPoints,
            weeklyComplianceRate = complianceRate,
        )
    }
}

/**
 * 现代 Bento Box（快餐盒 / 便当盒式分区容器）灵动健康看板
 */
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    guardianDays: Int = 1,
    welcomeTrigger: Int = 0,
    onScanClick: () -> Unit = {},
    onMealClick: (Long) -> Unit = {},
    onViewArchiveClick: () -> Unit = {},
    onAiAssistantClick: () -> Unit = {},
    viewModel: HomeDashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    AmbientGlowBackground(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 95.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 顶部便当盒状态区 (Header & AI Quick Access)
            item {
                BentoHeaderSection(
                    guardianDays = guardianDays,
                    status = state.riskStatus,
                    onAiAssistantClick = onAiAssistantClick,
                    onScanClick = onScanClick,
                )
            }

            // 2. Bento 主格 (Hero Container): 今日碳水达标与配额大圆环
            item {
                BentoHeroRingContainer(
                    todayCarbs = state.todayCarbIntake,
                    targetCarbs = state.dailyCarbTarget,
                    mealCount = state.todayMealCount,
                )
            }

            // 3. Bento 并排双副格 (Side-by-Side Dual Bento Boxes): 热量宏量格 + 7日平稳走势格
            item {
                BentoDualSideBySideRow(
                    calories = state.todayCalories,
                    fiber = state.todayFiber,
                    trendData = state.recent7DaysTrend,
                    complianceRate = state.weeklyComplianceRate,
                    targetCarbs = state.dailyCarbTarget,
                )
            }

            // 4. Bento 快餐盒餐具工具区 (Horizontal Quick Action Pills)
            item {
                BentoActionPillsRow(
                    onScanClick = onScanClick,
                    onAiAssistantClick = onAiAssistantClick,
                    onViewArchiveClick = onViewArchiveClick,
                )
            }

            // 5. Bento 餐盘小吃格 (Recent Meal & Today Tray)
            item {
                BentoMealsTrayContainer(
                    todayRecords = state.todayRecords,
                    latestRecord = state.latestRecord,
                    latestAnalysis = state.latestAnalysis,
                    onMealClick = onMealClick,
                    onScanClick = onScanClick,
                    onViewArchiveClick = onViewArchiveClick,
                )
            }

            // 6. Bento 甜品格 (GI 贴士与智能建议交互卡)
            item {
                BentoAdviceContainer(
                    advice = state.aiCoachAdvice,
                    onAiAssistantClick = onAiAssistantClick,
                )
            }
        }
    }
}

/**
 * 顶部导航与问候区
 */
@Composable
private fun BentoHeaderSection(
    guardianDays: Int,
    status: MetabolicRiskStatus,
    onAiAssistantClick: () -> Unit,
    onScanClick: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulseGlow")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) {
        in 5..11 -> "早安，生活家 ☀️"
        in 12..17 -> "午后好，保持平稳 🌿"
        else -> "夜晚安宁，代谢恢复中 🌙"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 第一行：简洁代谢达标状态标签 + 本机隐私提示（去除无意义圆点与外框堆砌）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = status.badgeBg,
            ) {
                Text(
                    text = status.title,
                    fontSize = 11.sp,
                    color = status.badgeColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_shield_check),
                    contentDescription = null,
                    tint = HealthPalette.brandGreen(),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "本地私有存储",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = HealthPalette.textSecondary(),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        // 第二行：全宽问候语与守护天数，零挤压、不换行
        Column {
            Text(
                text = greeting,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = HealthPalette.textPrimary(),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "已私有守护控糖 $guardianDays 天 · 指标平稳运行",
                fontSize = 12.sp,
                color = HealthPalette.textSecondary(),
            )
        }
    }
}

/**
 * Bento 主食格 (Hero Ring Container): 今日碳水达标环形进度
 */
@Composable
private fun BentoHeroRingContainer(
    todayCarbs: Float,
    targetCarbs: Float,
    mealCount: Int,
) {
    val progress = if (targetCarbs > 0f) (todayCarbs / targetCarbs).coerceIn(0f, 1f) else 0f
    val remaining = (targetCarbs - todayCarbs).coerceAtLeast(0f)

    GradientGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        elevation = 12.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧 Oripova 风格 230° 开口渐变弧形能量环 + 镜面端点光球
            Box(
                modifier = Modifier.size(118.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(106.dp)) {
                    val strokeW = 10.5.dp.toPx()
                    val diameter = size.minDimension - strokeW * 1.4f
                    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                    val arcSize = Size(diameter, diameter)
                    val startAngle = 155f
                    val totalSweep = 230f

                    // 半透明玻璃导轨底环
                    drawArc(
                        color = Color.White.copy(alpha = 0.18f),
                        startAngle = startAngle,
                        sweepAngle = totalSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )

                    val activeSweep = (totalSweep * progress).coerceAtLeast(if (progress > 0f) 6f else 0f)
                    if (activeSweep > 0f) {
                        // 外层柔焦发光弧晕
                        drawArc(
                            color = Color(0xFFA7F3D0).copy(alpha = 0.28f),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW + 6.dp.toPx(), cap = StrokeCap.Round),
                        )

                        // 高亮翡翠极光渐变进度弧
                        drawArc(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF6EE7B7),
                                    Color.White,
                                    Color(0xFFA7F3D0),
                                )
                            ),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        )
                    }

                    // 弧尾反光光球节点（进度为0时悬停在起点提示刻度）
                    val tipDeg = startAngle + activeSweep
                    val tipRad = tipDeg * (PI / 180.0)
                    val radius = diameter / 2f
                    val cx = size.width / 2f + (radius * cos(tipRad)).toFloat()
                    val cy = size.height / 2f + (radius * sin(tipRad)).toFloat()
                    val tipCenter = Offset(cx, cy)

                    drawCircle(
                        color = Color.White.copy(alpha = 0.34f),
                        radius = 8.5.dp.toPx(),
                        center = tipCenter,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 4.6.dp.toPx(),
                        center = tipCenter,
                    )
                    drawCircle(
                        color = Color(0xFF145337),
                        radius = 2.dp.toPx(),
                        center = tipCenter,
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        color = Color.White,
                    )
                    Text(
                        text = "已消耗",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // 右侧通透玻璃指标格
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "今日吸收碳水",
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        fontWeight = FontWeight.Medium,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(
                                width = 0.65.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent)
                                ),
                                shape = RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "已记 $mealCount 餐",
                            fontSize = 10.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = String.format(Locale.getDefault(), "%.1f", todayCarbs),
                        fontSize = 31.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineMedium.tabular(),
                        color = Color.White,
                    )
                    Text(
                        text = " / %.0fg".format(targetCarbs),
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.padding(bottom = 5.dp, start = 2.dp),
                    )
                }

                // 磨砂反光剩余配额胶囊
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(
                            width = 0.75.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(Color.White.copy(alpha = 0.48f), Color.Transparent)
                            ),
                            shape = RoundedCornerShape(14.dp),
                        ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "剩余配额预算",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.84f),
                        )
                        Text(
                            text = "%.1fg".format(remaining),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = if (remaining > 0f) Color(0xFFD1FAE5) else Color(0xFFFCA5A5),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bento 并排双副格 (Side-by-Side Dual Bento Boxes)
 * 参考 Mental Health 与 GI 灵动风格的双列容器
 */
@Composable
private fun BentoDualSideBySideRow(
    calories: Float,
    fiber: Float,
    trendData: List<Float>,
    complianceRate: Int,
    targetCarbs: Float,
) {
    val isDark = LocalIsDarkTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 左便当格：预估热量与宏量营养素 (淡暖杏色背景)
        GlassCard(
            modifier = Modifier
                .weight(1f)
                .height(138.dp),
            shape = RoundedCornerShape(24.dp),
            elevation = 4.dp,
            containerColor = HealthPalette.pastelButter(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_flame),
                        contentDescription = null,
                        tint = if (isDark) Color(0xFFFFB74D) else Color(0xFFB45309),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "预估热量",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HealthPalette.textPrimary(),
                    )
                }

                Column {
                    Text(
                        text = "%.0f".format(calories),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        color = HealthPalette.textPrimary(),
                    )
                    Text(
                        text = "kcal 能量摄入",
                        fontSize = 10.5.sp,
                        color = HealthPalette.textMuted(),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_leaf),
                            contentDescription = null,
                            tint = HealthPalette.brandGreen(),
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "膳食纤维 %.1fg".format(fiber),
                            fontSize = 11.sp,
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = HealthPalette.textSecondary(),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    // 营养能量对比微型视觉条
                    val fiberRatio = (fiber / 30f).coerceIn(0.08f, 1f)
                    val energyRatio = (calories / 2000f).coerceIn(0.10f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background((if (isDark) Color.White else Color(0xFF78350F)).copy(alpha = 0.12f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(energyRatio)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color(0xFFF59E0B), Color(0xFFD97706))
                                    )
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fiberRatio * 0.6f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(HealthPalette.brandGreen()),
                        )
                    }
                }
            }
        }

        // 右便当格：7日平稳发光走势曲线 + 终点光晕节点 (Oripova 曲线语言)
        GlassCard(
            modifier = Modifier
                .weight(1f)
                .height(138.dp),
            shape = RoundedCornerShape(24.dp),
            elevation = 4.dp,
            containerColor = HealthPalette.pastelMint(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_trending_up),
                        contentDescription = null,
                        tint = HealthPalette.brandGreen(),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "7日平稳度",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HealthPalette.textPrimary(),
                    )
                }

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$complianceRate%",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        color = HealthPalette.textPrimary(),
                    )
                    Text(
                        text = " 达标率",
                        fontSize = 10.5.sp,
                        color = HealthPalette.textMuted(),
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }

                // 嵌入发光平滑曲线 + 垂直虚线准心 + 终点光晕
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (trendData.isEmpty()) return@Canvas

                        val maxVal = (trendData.maxOrNull() ?: targetCarbs).coerceAtLeast(targetCarbs) * 1.15f
                        val minVal = 0f
                        val w = size.width
                        val h = size.height
                        val padRight = 5.dp.toPx()
                        val stepX = (w - padRight) / (trendData.size - 1).coerceAtLeast(1)

                        val points = trendData.mapIndexed { index, value ->
                            val ratio = ((value - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
                            Offset(x = index * stepX, y = h - ratio * h * 0.78f - 4.dp.toPx())
                        }

                        val strokePath = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            for (i in 1 until points.size) {
                                val prev = points[i - 1]
                                val curr = points[i]
                                val cx = (prev.x + curr.x) / 2f
                                cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(strokePath)
                            lineTo(points.last().x, h)
                            lineTo(points.first().x, h)
                            close()
                        }

                        val lineAccent = if (isDark) Color(0xFF34D399) else Color(0xFF1B6B46)
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    lineAccent.copy(alpha = 0.28f),
                                    Color.Transparent,
                                )
                            ),
                        )

                        drawPath(
                            path = strokePath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(lineAccent.copy(alpha = 0.55f), lineAccent)
                            ),
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                        )

                        val endPt = points.last()
                        drawLine(
                            color = lineAccent.copy(alpha = 0.35f),
                            start = Offset(endPt.x, endPt.y),
                            end = Offset(endPt.x, h),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f),
                        )
                        drawCircle(
                            color = lineAccent.copy(alpha = 0.28f),
                            radius = 6.dp.toPx(),
                            center = endPt,
                        )
                        drawCircle(
                            color = lineAccent,
                            radius = 3.dp.toPx(),
                            center = endPt,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bento 快餐盒操作胶囊区 (Quick Action Pills Row)
 */
@Composable
private fun BentoActionPillsRow(
    onScanClick: () -> Unit,
    onAiAssistantClick: () -> Unit,
    onViewArchiveClick: () -> Unit,
) {
    val brandGreen = HealthPalette.brandGreen()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 问 GI 助手（首页唯一 AI 助手入口，与右侧严格 1:1 等宽，无边框纯填充）
        Box(
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(HealthPalette.pastelMint())
                .clickable { onAiAssistantClick() },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_bot),
                    contentDescription = null,
                    tint = brandGreen,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "问 GI 助手",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HealthPalette.textPrimary(),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        // 看统计看板（与左侧严格 1:1 等宽，无边框浮起质感）
        GlassCard(
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .clickable { onViewArchiveClick() },
            shape = RoundedCornerShape(16.dp),
            elevation = 4.dp,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_chart_column_stacked),
                        contentDescription = null,
                        tint = brandGreen,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "统计看板",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HealthPalette.textPrimary(),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Bento 餐盘格子托盘 (Meals Tray Container)
 */
@Composable
private fun BentoMealsTrayContainer(
    todayRecords: List<FoodRecord>,
    latestRecord: FoodRecord?,
    latestAnalysis: AnalysisResultJson?,
    onMealClick: (Long) -> Unit,
    onScanClick: () -> Unit,
    onViewArchiveClick: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        elevation = 5.dp,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_utensils),
                        contentDescription = null,
                        tint = HealthPalette.brandGreen(),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "今日餐盘便当格子",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = HealthPalette.textPrimary(),
                    )
                }
                Text(
                    text = "全部记录 ->",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) HealthPalette.Primary else HealthPalette.Secondary,
                    modifier = Modifier.clickable { onViewArchiveClick() },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (todayRecords.isEmpty()) {
                // 直接将插画与引导文案铺设在卡片表层，彻底去除“卡片套卡片套边框套图片”的嵌套感
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onScanClick() }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.illu_empty_plate),
                        contentDescription = "今日餐盘虚位以待",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "今日暂无用餐记录",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = HealthPalette.textPrimary(),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "点击此处或右下角相机，即刻测算餐后 ΔG 曲线",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = HealthPalette.textMuted(),
                        )
                    }
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(todayRecords) { record ->
                        Box(
                            modifier = Modifier
                                .width(148.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(HealthPalette.chipSurface())
                                .clickable { onMealClick(record.id) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                val imageList = remember(record.imagePath) {
                                    record.imagePath.split("|").map { it.trim() }.filter { it.isNotBlank() }
                                }
                                val firstImage = imageList.firstOrNull().orEmpty()

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(HealthPalette.cardBorder()),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (firstImage.isNotBlank()) {
                                        var isImageError by remember(firstImage) { mutableStateOf(false) }

                                        if (!isImageError) {
                                            val imageModel = remember(firstImage) {
                                                if (firstImage.startsWith("/")) File(firstImage) else firstImage
                                            }
                                            AsyncImage(
                                                model = ImageRequest.Builder(LocalContext.current)
                                                    .data(imageModel)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = record.dishName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                                onError = { isImageError = true },
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(LucideR.drawable.lucide_ic_utensils),
                                                contentDescription = null,
                                                tint = HealthPalette.textMuted(),
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }

                                        if (imageList.size > 1) {
                                            Surface(
                                                shape = RoundedCornerShape(bottomStart = 6.dp, topEnd = 6.dp),
                                                color = Color.Black.copy(alpha = 0.65f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(3.dp),
                                            ) {
                                                Text(
                                                    text = "${imageList.size}图",
                                                    color = Color.White,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        Icon(
                                            painter = painterResource(LucideR.drawable.lucide_ic_utensils),
                                            contentDescription = null,
                                            tint = HealthPalette.textMuted(),
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = record.dishName.ifBlank { "餐盘记录" },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = HealthPalette.textPrimary(),
                                )

                                val timeStr = remember(record.recordDate) {
                                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(record.recordDate))
                                }
                                Text(
                                    text = timeStr,
                                    fontSize = 11.sp,
                                    color = HealthPalette.textMuted(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bento 甜品格：今日 GI 代谢贴士纯展示卡（去圆圈图标堆叠，极简左竖条引导）
 */
@Composable
private fun BentoAdviceContainer(
    advice: String,
    onAiAssistantClick: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = 4.dp,
        containerColor = HealthPalette.cardBackground(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(HealthPalette.brandGreen(), Color(0xFF34D399))
                        )
                    ),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_sparkles),
                        contentDescription = null,
                        tint = HealthPalette.brandGreen(),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "今日 GI 代谢贴士",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = HealthPalette.textPrimary(),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = advice,
                    fontSize = 12.sp,
                    color = HealthPalette.textSecondary(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 17.5.sp,
                )
            }
        }
    }
}
