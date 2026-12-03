package com.example.diabetesassistant.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.composables.icons.lucide.R as LucideR
import com.example.diabetesassistant.data.local.BuiltInCarbFallback
import com.example.diabetesassistant.data.model.Dish
import com.example.diabetesassistant.data.model.FoodCategory
import com.example.diabetesassistant.data.model.Ingredient
import com.example.diabetesassistant.data.model.InsulinType
import com.example.diabetesassistant.domain.algorithm.FocusLevel
import com.example.diabetesassistant.domain.algorithm.FocusPeriod
import com.example.diabetesassistant.domain.algorithm.FocusPeriodAnalyzer
import com.example.diabetesassistant.domain.algorithm.InsulinBandResult
import com.example.diabetesassistant.domain.algorithm.InsulinTiming
import com.example.diabetesassistant.domain.algorithm.PhysiologicalStressTag
import com.example.diabetesassistant.domain.algorithm.PostMealFeedbackStatus
import com.example.diabetesassistant.ui.components.AmbientGlowBackground
import com.example.diabetesassistant.ui.components.DeltaGConfidenceChart
import com.example.diabetesassistant.ui.components.GlassCard
import com.example.diabetesassistant.ui.components.SpringSegmentedCapsule
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.example.diabetesassistant.ui.theme.tabular
import java.io.File
import kotlin.math.roundToInt

private val BandBlue = Color(0xFF3B82F6)
private val BandGreen = Color(0xFF22C55E)
private val BandOrange = Color(0xFFF59E0B)
private val BandRed = Color(0xFFEF4444)

private data class StapleUnitPreset(
    val label: String,
    val grams: Int,
)

private enum class StapleKind(
    val shortName: String,
    val carbsPer100g: Float,
    val unitPresets: List<StapleUnitPreset>,
) {
    RICE(
        shortName = "米饭",
        carbsPer100g = 28.6f,
        unitPresets = listOf(
            StapleUnitPreset("半碗", 75),
            StapleUnitPreset("1碗", 150),
            StapleUnitPreset("1.5碗", 225),
        ),
    ),
    NOODLES(
        shortName = "面条",
        carbsPer100g = 24.7f,
        unitPresets = listOf(
            StapleUnitPreset("小碗", 120),
            StapleUnitPreset("1碗", 200),
            StapleUnitPreset("大碗", 300),
        ),
    ),
    RICE_NOODLES(
        shortName = "米粉",
        carbsPer100g = 25.0f,
        unitPresets = listOf(
            StapleUnitPreset("小碗", 120),
            StapleUnitPreset("1碗", 200),
            StapleUnitPreset("大碗", 300),
        ),
    ),
    STEAMED_BUN(
        shortName = "馒头",
        carbsPer100g = 47.0f,
        unitPresets = listOf(
            StapleUnitPreset("半个", 40),
            StapleUnitPreset("1个", 80),
            StapleUnitPreset("2个", 160),
        ),
    ),
    BAOZI(
        shortName = "包子",
        carbsPer100g = 30.0f,
        unitPresets = listOf(
            StapleUnitPreset("1个", 75),
            StapleUnitPreset("2个", 150),
            StapleUnitPreset("3个", 225),
        ),
    ),
    PORRIDGE(
        shortName = "粥品",
        carbsPer100g = 9.8f,
        unitPresets = listOf(
            StapleUnitPreset("半碗", 125),
            StapleUnitPreset("1碗", 250),
            StapleUnitPreset("大碗", 380),
        ),
    ),
    SWEET_POTATO(
        shortName = "薯类",
        carbsPer100g = 20.1f,
        unitPresets = listOf(
            StapleUnitPreset("半个", 75),
            StapleUnitPreset("1个", 150),
            StapleUnitPreset("2个", 300),
        ),
    ),
    MULTIGRAIN_RICE(
        shortName = "杂粮饭",
        carbsPer100g = 23.5f,
        unitPresets = listOf(
            StapleUnitPreset("半碗", 75),
            StapleUnitPreset("1碗", 150),
            StapleUnitPreset("1.5碗", 225),
        ),
    ),
}

private data class StapleSupplementEntry(
    val id: Long,
    val kind: StapleKind = StapleKind.RICE,
    val gramsText: String = "",
) {
    val carbsG: Float
        get() = ((gramsText.toFloatOrNull() ?: 0f).coerceAtLeast(0f)) * kind.carbsPer100g / 100f
}

@Composable
fun ArchiveDetailScreen(
    uiState: ArchiveDetailUiState,
    onStapleIntakeChange: (Float) -> Unit = {},
    onVegIntakeChange: (Float) -> Unit = {},
    onMeatIntakeChange: (Float) -> Unit = {},
    onBloodSugarChange: (Float) -> Unit = {},
    onInsulinTypeChange: (InsulinType) -> Unit = {},
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onMeatRatioChange: (Float) -> Unit = {},
    onIntakePercentChange: (Float) -> Unit = {},
    onManualStapleCarbsChange: (Float) -> Unit = {},
    onToggleStressTag: (PhysiologicalStressTag) -> Unit = {},
    onPreMealBgOptionalChange: (Float?) -> Unit = {},
    onActualInsulinDoseChange: (Float?) -> Unit = {},
    onInsulinTimingChange: (InsulinTiming) -> Unit = {},
    onSubmitPostMealFeedback: (PostMealFeedbackStatus, Float?) -> Unit = { _, _ -> },
) {
    val bgCanvas = HealthPalette.canvasBackground()
    val brandGreen = HealthPalette.brandGreen()

    AmbientGlowBackground(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部极简导航栏（主标题与右侧 ICR 徽标严格对齐，副标题全宽下沉不挤压）
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = HealthPalette.cardBackground(),
                border = BorderStroke(1.dp, HealthPalette.cardBorder()),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        onClick = onBack,
                        shape = CircleShape,
                        color = HealthPalette.chipSurface(),
                        border = BorderStroke(1.dp, HealthPalette.chipBorder()),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_arrow_left),
                                contentDescription = "返回",
                                tint = HealthPalette.textPrimary(),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (uiState.savedFoodRecordId != null && uiState.savedFoodRecordId > 0L) {
                                    "餐食代谢复盘"
                                } else {
                                    "餐盘识别详情"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = HealthPalette.textPrimary(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = brandGreen.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, brandGreen.copy(alpha = 0.25f)),
                            ) {
                                Text(
                                    text = "碳水比 1:${formatCleanCarb(uiState.effectiveIcr)}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    fontSize = 10.5.sp,
                                    color = brandGreen,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = "视觉精算与代谢动力学建模 · 仅供参考",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            color = HealthPalette.textMuted(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (uiState.error != null) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = HealthPalette.Danger.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, HealthPalette.Danger.copy(alpha = 0.30f)),
                            ) {
                                Text(
                                    text = uiState.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HealthPalette.Danger,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    // ── Layer 1：顶部实拍原图与核心指标条 ──────────────────
                    item {
                        Layer1PhotoAndSummary(
                            imageUri = uiState.imageUri,
                            totalCarbIntake = uiState.totalCarbIntake,
                            weightedGi = uiState.weightedGi,
                            confidenceLabel = uiState.confidence.label,
                            isRecalculating = uiState.isRecalculating,
                        )
                    }

                    // ── Layer 2：每一道菜的卡片组件（STAPLE 置顶，FlowRow 一行多原料）──
                    val dishes = uiState.recognitionResult?.dishes ?: emptyList()
                    if (dishes.isNotEmpty()) {
                        items(dishes.size) { index ->
                            val dish = dishes[index]
                            Layer2DishCard(
                                dish = dish,
                                stagedImages = uiState.stagedImages,
                                carbMap = uiState.ingredientCarbsMap,
                                stapleIntake = uiState.stapleIntake,
                                vegIntake = uiState.vegIntake,
                                meatIntake = uiState.meatIntake,
                            )
                        }
                    }

                    // ── Layer 3：主食明确状态条与一键补充入口（粉、面、饭、粥等）──
                    item {
                        Layer3StapleSupplementCard(
                            dishes = dishes,
                            manualStapleCarbsG = uiState.manualStapleCarbsG,
                            stapleIntake = uiState.stapleIntake,
                            onManualStapleCarbsChange = onManualStapleCarbsChange,
                        )
                    }

                    // ── Layer 4：可折叠超薄行高“211 三类份量进阶复盘”抽屉 ───────
                    item {
                        Layer4Compact211Drawer(
                            stapleIntake = uiState.stapleIntake,
                            vegIntake = uiState.vegIntake,
                            meatIntake = uiState.meatIntake,
                            onStapleIntakeChange = onStapleIntakeChange,
                            onVegIntakeChange = onVegIntakeChange,
                            onMeatIntakeChange = onMeatIntakeChange,
                        )
                    }

                    // ── Layer 5：ΔG 增量趋势与置信区间卡 + 可选餐前血糖 + 日常生理状态 ──
                    item {
                        Layer5DeltaGPredictionCard(
                            uiState = uiState,
                            onPreMealBgOptionalChange = onPreMealBgOptionalChange,
                            onToggleStressTag = onToggleStressTag,
                        )
                    }

                    // ── Layer 6：个人参考胰岛素区间色带与实际注射回填区 ────────────
                    item {
                        Layer6InsulinReferenceCard(
                            band = uiState.insulinBand,
                            insulinType = uiState.insulinType,
                            effectiveIcr = uiState.effectiveIcr,
                            actualInsulinDoseIU = uiState.actualInsulinDoseIU,
                            insulinTiming = uiState.insulinTiming,
                            onInsulinTypeChange = onInsulinTypeChange,
                            onActualInsulinDoseChange = onActualInsulinDoseChange,
                            onInsulinTimingChange = onInsulinTimingChange,
                        )
                    }

                    // ── Layer 7：餐后 4~6 小时反馈与双闭环敏感度校准卡 ─────────────
                    item {
                        Layer7PostMealFeedbackCard(
                            feedbackStatus = uiState.postMealFeedbackStatus,
                            actualPostMealBg = uiState.postMealActualBg,
                            kUser = uiState.kUser,
                            effectiveIcr = uiState.effectiveIcr,
                            calibrationSummary = uiState.calibrationSummary,
                            onSubmitFeedback = onSubmitPostMealFeedback,
                        )
                    }
                }

                SaveBottomBar(
                    isSaving = uiState.isSaving,
                    isSaved = uiState.savedFoodRecordId != null,
                    onClick = onSave,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    bgCanvas.copy(alpha = 0f),
                                    bgCanvas.copy(alpha = 0.94f),
                                    bgCanvas,
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

// =========================================================================
// Layer 1：顶部实拍原图展示 + 净碳水 / 加权 GI 临床极简概览条
// =========================================================================

@Composable
private fun Layer1PhotoAndSummary(
    imageUri: String,
    totalCarbIntake: Float,
    weightedGi: Float,
    confidenceLabel: String,
    isRecalculating: Boolean,
) {
    val images = remember(imageUri) {
        imageUri.split("|").filter { it.isNotBlank() }
    }
    val brandGreen = HealthPalette.brandGreen()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (images.size == 1) {
            val singleUri = images.first()
            val model = remember(singleUri) { if (singleUri.startsWith("/")) File(singleUri) else singleUri }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = HealthPalette.cardBackground(),
                border = BorderStroke(1.dp, HealthPalette.cardBorder()),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(model)
                        .crossfade(true)
                        .build(),
                    contentDescription = "餐盘实拍照片",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(192.dp),
                    contentScale = ContentScale.Crop,
                )
            }
        } else if (images.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(images) { uri ->
                    val model = remember(uri) { if (uri.startsWith("/")) File(uri) else uri }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HealthPalette.cardBackground(),
                        border = BorderStroke(1.dp, HealthPalette.cardBorder()),
                        modifier = Modifier.size(width = 164.dp, height = 132.dp),
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(model)
                                .crossfade(true)
                                .build(),
                            contentDescription = "餐盘多角度实拍",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
        }

        // 结论概览条（无边框纯填充，清晰阴影质感）
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            elevation = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "本餐实际摄入净碳水",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthPalette.textMuted(),
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = formatCleanCarb(totalCarbIntake),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = brandGreen,
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                        )
                        Text(
                            text = "g",
                            fontSize = 12.sp,
                            color = HealthPalette.textSecondary(),
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("加权 GI", style = MaterialTheme.typography.labelSmall, color = HealthPalette.textMuted())
                        Text(
                            text = "${weightedGi.roundToInt()}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HealthPalette.textPrimary(),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(HealthPalette.chipSurface())
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (isRecalculating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(10.dp),
                                strokeWidth = 1.5.dp,
                                color = brandGreen,
                            )
                        }
                        Text(
                            text = confidenceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = HealthPalette.textSecondary(),
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// Layer 2：每一道菜的卡片组件（STAPLE 置顶，FlowRow 一行多原料标签）
// =========================================================================

@Composable
private fun Layer2DishCard(
    dish: Dish,
    stagedImages: List<String>,
    carbMap: Map<String, Float>,
    stapleIntake: Float,
    vegIntake: Float,
    meatIntake: Float,
) {
    val dishCategory = dish.resolvedCategory()
    val dishIntakeFactor = when (dishCategory) {
        FoodCategory.STAPLE -> stapleIntake
        FoodCategory.VEGETABLE -> vegIntake
        FoodCategory.MEAT -> meatIntake
    }.coerceIn(0f, 1f)

    // 计算菜品中各原料的实际贡献碳水（不再显示“每100g”）
    val ingredientContribs = remember(dish, carbMap, stapleIntake, vegIntake, meatIntake) {
        dish.ingredients.map { ing ->
            val cat = FoodCategory.from(ing.category, ing.name)
            val catScale = when (cat) {
                FoodCategory.STAPLE -> stapleIntake
                FoodCategory.VEGETABLE -> vegIntake
                FoodCategory.MEAT -> meatIntake
            }.coerceIn(0f, 1f)
            val rawCarbs = computeIngredientDirectCarbs(ing, carbMap)
            Triple(ing, cat, rawCarbs * catScale)
        }
    }

    val dishCarbTotal = if (ingredientContribs.isNotEmpty()) {
        ingredientContribs.sumOf { it.third.toDouble() }.toFloat()
    } else {
        (dish.carbsG ?: 0f) * dishIntakeFactor
    }

    val thumbUri = dish.croppedImagePath?.takeIf { it.isNotBlank() }
        ?: stagedImages.getOrNull(dish.imageIndex)
        ?: stagedImages.firstOrNull()
    val thumbModel = remember(thumbUri) {
        thumbUri?.let { if (it.startsWith("/")) File(it) else it }
    }

    val (catLabel, catIconRes, catTextColor, catBgColor, catBorderColor) = categoryStyle(dishCategory)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (thumbModel != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(thumbModel)
                                .crossfade(true)
                                .build(),
                            contentDescription = dish.dishName,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = dish.dishName.ifBlank { "餐食菜品" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = HealthPalette.textPrimary(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            // 无边框类目直接填充标签（始终完整保留不截断）
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(catBgColor)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(painterResource(catIconRes), null, tint = catTextColor, modifier = Modifier.size(11.dp))
                                Text(
                                    text = catLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = catTextColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        if (!dish.containerDesc.isNullOrBlank()) {
                            Text(
                                text = dish.containerDesc,
                                style = MaterialTheme.typography.labelSmall,
                                lineHeight = 15.sp,
                                color = HealthPalette.textMuted(),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Text(
                    text = "${formatCleanCarb(dishCarbTotal)}g 碳水",
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = catTextColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 8.dp, top = 2.dp),
                )
            }

            if (ingredientContribs.isNotEmpty()) {
                WrapChipRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalSpacing = 6.dp,
                    verticalSpacing = 6.dp,
                ) {
                    ingredientContribs.forEach { (ing, cat, estCarb) ->
                        val (_, iconRes, textColor, bgColor, _) = categoryStyle(cat)
                        // 食材标签采用无边框直接柔色填充形式
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(bgColor)
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                tint = textColor,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "${ing.name} · ${formatCleanCarb(estCarb)}g 碳水",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = textColor,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// Layer 3：可展开多行主食补充组件（左 3/10 上弹窗选种 · 中 5/10 单位预设+克重 · 右 2/10 加行）
// =========================================================================

@Composable
private fun Layer3StapleSupplementCard(
    dishes: List<Dish>,
    manualStapleCarbsG: Float,
    stapleIntake: Float,
    onManualStapleCarbsChange: (Float) -> Unit,
) {
    val hasDetectedStaple = dishes.any { it.resolvedCategory() == FoodCategory.STAPLE }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var nextRowId by remember { mutableLongStateOf(1L) }

    val entries = remember {
        mutableStateListOf<StapleSupplementEntry>().apply {
            if (manualStapleCarbsG > 0.5f) {
                val estGrams = (manualStapleCarbsG / (StapleKind.RICE.carbsPer100g / 100f)).roundToInt()
                add(StapleSupplementEntry(id = 0L, kind = StapleKind.RICE, gramsText = estGrams.toString()))
            } else {
                add(StapleSupplementEntry(id = 0L, kind = StapleKind.RICE, gramsText = ""))
            }
        }
    }

    LaunchedEffect(manualStapleCarbsG) {
        val currentSum = entries.sumOf { it.carbsG.toDouble() }.toFloat()
        if (manualStapleCarbsG > 0.5f && kotlin.math.abs(currentSum - manualStapleCarbsG) > 0.8f) {
            val estGrams = (manualStapleCarbsG / (StapleKind.RICE.carbsPer100g / 100f)).roundToInt()
            entries.clear()
            entries.add(StapleSupplementEntry(id = 0L, kind = StapleKind.RICE, gramsText = estGrams.toString()))
        } else if (manualStapleCarbsG <= 0.1f && currentSum > 0.5f) {
            entries.clear()
            entries.add(StapleSupplementEntry(id = 0L, kind = StapleKind.RICE, gramsText = ""))
        }
    }

    fun emitTotalCarbs() {
        val total = entries.sumOf { it.carbsG.toDouble() }.toFloat()
        onManualStapleCarbsChange(total)
    }

    val stapleText = HealthPalette.stapleText()
    val stapleBg = HealthPalette.stapleBg()
    val stapleBorder = HealthPalette.stapleBorder()

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = 4.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 可点击折叠/向下展开标题行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_wheat), null, tint = stapleText, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasDetectedStaple) "补充额外主食" else "暂未检出主食 · 点击补充",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = HealthPalette.textPrimary(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (expanded) "可按碗/个预设或输入精细克重，支持多行叠加" else "展开按种类与份量补充粉、面、饭、粥、馒头等",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.5.sp,
                            color = HealthPalette.textMuted(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (manualStapleCarbsG > 0.2f) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(stapleBg)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            val effectiveManual = manualStapleCarbsG * stapleIntake.coerceIn(0f, 1f)
                            val badgeStr = if (stapleIntake < 0.99f) {
                                "+${formatCleanCarb(effectiveManual)}g (${(stapleIntake * 100).roundToInt()}%)"
                            } else {
                                "+${formatCleanCarb(manualStapleCarbsG)}g 碳水"
                            }
                            Text(
                                text = badgeStr,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontSize = 10.5.sp,
                                color = stapleText,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Icon(
                        painter = painterResource(if (expanded) LucideR.drawable.lucide_ic_chevron_up else LucideR.drawable.lucide_ic_chevron_down),
                        contentDescription = null,
                        tint = HealthPalette.textSecondary(),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = HealthPalette.cardBorder(), thickness = 1.dp)

                    entries.forEachIndexed { index, entry ->
                        StapleSupplementLayerRow(
                            entry = entry,
                            canRemove = entries.size > 1,
                            onSelectKind = { newKind ->
                                val firstPresetGrams = newKind.unitPresets.getOrNull(1)?.grams
                                    ?: newKind.unitPresets.firstOrNull()?.grams
                                    ?: 100
                                val nextGrams = if (entry.gramsText.isBlank()) "" else firstPresetGrams.toString()
                                entries[index] = entry.copy(kind = newKind, gramsText = nextGrams)
                                emitTotalCarbs()
                            },
                            onGramsChange = { newGrams ->
                                entries[index] = entry.copy(gramsText = newGrams)
                                emitTotalCarbs()
                            },
                            onAddLayer = {
                                val nextId = nextRowId++
                                entries.add(StapleSupplementEntry(id = nextId, kind = StapleKind.RICE, gramsText = ""))
                            },
                            onRemoveLayer = {
                                if (entries.size > 1) {
                                    entries.removeAt(index)
                                    emitTotalCarbs()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StapleSupplementLayerRow(
    entry: StapleSupplementEntry,
    canRemove: Boolean,
    onSelectKind: (StapleKind) -> Unit,
    onGramsChange: (String) -> Unit,
    onAddLayer: () -> Unit,
    onRemoveLayer: () -> Unit,
) {
    var showKindPopup by remember { mutableStateOf(false) }
    val brandGreen = HealthPalette.brandGreen()
    val stapleText = HealthPalette.stapleText()
    val stapleBg = HealthPalette.stapleBg()
    val stapleBorder = HealthPalette.stapleBorder()

    val abovePositionProvider = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val x = anchorBounds.left.coerceIn(12, (windowSize.width - popupContentSize.width - 12).coerceAtLeast(12))
                val yAbove = anchorBounds.top - popupContentSize.height - 10
                val y = if (yAbove >= 16) yAbove else (anchorBounds.bottom + 8)
                return IntOffset(x, y)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ── 左侧 3/10：无边框柔色主食种类选择按钮（点击在正上方弹出 4x2 网格）──
        Box(modifier = Modifier.weight(3f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(stapleBg)
                    .clickable { showKindPopup = !showKindPopup }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = entry.kind.shortName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = stapleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    painter = painterResource(if (showKindPopup) LucideR.drawable.lucide_ic_chevron_down else LucideR.drawable.lucide_ic_chevron_up),
                    contentDescription = "选择主食种类",
                    tint = stapleText,
                    modifier = Modifier.size(13.dp),
                )
            }

            if (showKindPopup) {
                Popup(
                    popupPositionProvider = abovePositionProvider,
                    onDismissRequest = { showKindPopup = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = HealthPalette.cardBackground(),
                        shadowElevation = 14.dp,
                        modifier = Modifier.width(248.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "选择主食种类",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = HealthPalette.textSecondary(),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                StapleKind.entries.chunked(4).forEach { rowKinds ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        rowKinds.forEach { kind ->
                                            val selected = kind == entry.kind
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(30.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (selected) stapleBg else HealthPalette.chipSurface())
                                                    .clickable {
                                                        showKindPopup = false
                                                        onSelectKind(kind)
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = kind.shortName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 11.sp,
                                                    color = if (selected) stapleText else HealthPalette.textPrimary(),
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── 中间 5/10：无边框分量预设（碗/个等） + 精细克重输入 ──
        Column(
            modifier = Modifier.weight(5f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                entry.kind.unitPresets.forEach { preset ->
                    val currentGrams = entry.gramsText.toIntOrNull()
                    val selected = currentGrams == preset.grams
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(25.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) brandGreen.copy(alpha = 0.16f) else HealthPalette.chipSurface())
                            .clickable {
                                onGramsChange(if (selected) "" else preset.grams.toString())
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.5.sp,
                            color = if (selected) brandGreen else HealthPalette.textSecondary(),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(HealthPalette.chipSurface())
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (entry.gramsText.isEmpty()) {
                            Text(
                                text = "克重",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.5.sp,
                                color = HealthPalette.textMuted(),
                            )
                        }
                        BasicTextField(
                            value = entry.gramsText,
                            onValueChange = { raw ->
                                onGramsChange(raw.filter { it.isDigit() }.take(4))
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.tabular().copy(
                                fontSize = 11.sp,
                                color = HealthPalette.textPrimary(),
                                fontWeight = FontWeight.SemiBold,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            cursorBrush = SolidColor(brandGreen),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        text = "g",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = HealthPalette.textMuted(),
                    )
                }
                Text(
                    text = "≈${formatCleanCarb(entry.carbsG)}g",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    fontSize = 10.5.sp,
                    color = stapleText,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        // ── 最右侧 2/10：无边框加号新增一层（多行时附带删行图标）──
        Row(
            modifier = Modifier.weight(2f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
        ) {
            if (canRemove) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(HealthPalette.chipSurface())
                        .clickable { onRemoveLayer() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_x),
                        contentDescription = "删除此行",
                        tint = HealthPalette.textMuted(),
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(brandGreen.copy(alpha = 0.14f))
                    .clickable { onAddLayer() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_plus),
                    contentDescription = "新增一种主食",
                    tint = brandGreen,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

// =========================================================================
// Layer 4：可折叠超薄行高（~40dp/row）“211 三类份量进阶复盘”抽屉
// =========================================================================

@Composable
private fun Layer4Compact211Drawer(
    stapleIntake: Float,
    vegIntake: Float,
    meatIntake: Float,
    onStapleIntakeChange: (Float) -> Unit,
    onVegIntakeChange: (Float) -> Unit,
    onMeatIntakeChange: (Float) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = 4.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_sliders_horizontal),
                        contentDescription = null,
                        tint = HealthPalette.brandGreen(),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "211 份量调节",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = HealthPalette.textPrimary(),
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "主 ${(stapleIntake * 100).roundToInt()}% · 菜 ${(vegIntake * 100).roundToInt()}% · 肉 ${(meatIntake * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        fontSize = 10.5.sp,
                        color = HealthPalette.textMuted(),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        painter = painterResource(if (expanded) LucideR.drawable.lucide_ic_chevron_up else LucideR.drawable.lucide_ic_chevron_down),
                        contentDescription = null,
                        tint = HealthPalette.textSecondary(),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                ) {
                    HorizontalDivider(color = HealthPalette.cardBorder(), thickness = 1.dp)
                    Spacer(Modifier.height(4.dp))
                    Compact211SliderRow(
                        label = "主食",
                        iconRes = LucideR.drawable.lucide_ic_wheat,
                        accent = HealthPalette.stapleText(),
                        value = stapleIntake,
                        onValueChange = onStapleIntakeChange,
                    )
                    Compact211SliderRow(
                        label = "蔬菜",
                        iconRes = LucideR.drawable.lucide_ic_leaf,
                        accent = HealthPalette.vegetableText(),
                        value = vegIntake,
                        onValueChange = onVegIntakeChange,
                    )
                    Compact211SliderRow(
                        label = "荤菜",
                        iconRes = LucideR.drawable.lucide_ic_beef,
                        accent = HealthPalette.proteinText(),
                        value = meatIntake,
                        onValueChange = onMeatIntakeChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun Compact211SliderRow(
    label: String,
    @DrawableRes iconRes: Int,
    accent: Color,
    value: Float,
    onValueChange: (Float) -> Unit,
) {
    val safeValue = value.coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(iconRes), null, tint = accent, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = HealthPalette.textPrimary(),
            modifier = Modifier.width(32.dp),
        )
        Slider(
            value = safeValue,
            onValueChange = { onValueChange((it * 20f).roundToInt() / 20f) },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = HealthPalette.chipSurface(),
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${(safeValue * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = accent,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(38.dp),
        )
    }
}

// =========================================================================
// Layer 5：ΔG 血糖增量趋势与置信区间卡 + 可选 G₀ + 日常生理轻标签（零倍率文案）
// =========================================================================

private fun sanitizeDecimalInput(raw: String, maxLen: Int = 5): String {
    val sb = StringBuilder()
    var hasDot = false
    for (ch in raw) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.' && !hasDot) {
            if (sb.isEmpty()) sb.append('0')
            sb.append('.')
            hasDot = true
        }
        if (sb.length >= maxLen) break
    }
    return sb.toString()
}

@Composable
private fun Layer5DeltaGPredictionCard(
    uiState: ArchiveDetailUiState,
    onPreMealBgOptionalChange: (Float?) -> Unit,
    onToggleStressTag: (PhysiologicalStressTag) -> Unit,
) {
    var isPreMealFocused by remember { mutableStateOf(false) }
    var preMealText by remember(uiState.savedFoodRecordId) {
        mutableStateOf(uiState.preMealBgOptional?.let { "%.1f".format(it) } ?: "")
    }
    LaunchedEffect(uiState.preMealBgOptional, isPreMealFocused) {
        if (!isPreMealFocused) {
            preMealText = uiState.preMealBgOptional?.let { "%.1f".format(it) } ?: ""
        }
    }
    val brandGreen = HealthPalette.brandGreen()

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_activity), null, tint = brandGreen, modifier = Modifier.size(16.dp))
                Column {
                    Text(
                        text = "餐后 ΔG 血糖增量曲线",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = HealthPalette.textPrimary(),
                    )
                    Text(
                        text = "横向拖拽查看 0~240 分钟波动区间",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.5.sp,
                        color = HealthPalette.textMuted(),
                    )
                }
            }

            DeltaGConfidenceChart(
                points = uiState.bloodSugarPrediction?.points ?: emptyList(),
                confidence = uiState.confidence,
                preMealBgOptional = uiState.preMealBgOptional,
            )

            HorizontalDivider(color = HealthPalette.cardBorder().copy(alpha = 0.6f), thickness = 1.dp)

            // 紧凑型：无边框可选餐前实测血糖输入框
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "餐前血糖 (选填)",
                    style = MaterialTheme.typography.labelMedium,
                    color = HealthPalette.textPrimary(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(HealthPalette.chipSurface())
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (preMealText.isEmpty()) {
                            Text("未测量", style = MaterialTheme.typography.labelSmall, fontSize = 11.sp, color = HealthPalette.textMuted())
                        }
                        BasicTextField(
                            value = preMealText,
                            onValueChange = { raw ->
                                val clean = sanitizeDecimalInput(raw)
                                preMealText = clean
                                val parsed = clean.toFloatOrNull()
                                if (clean.isEmpty()) {
                                    onPreMealBgOptionalChange(null)
                                } else if (parsed != null && parsed >= 2.0f) {
                                    onPreMealBgOptionalChange(parsed)
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.tabular().copy(
                                color = HealthPalette.textPrimary(),
                                fontWeight = FontWeight.SemiBold,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            cursorBrush = SolidColor(brandGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    val nowFocused = focusState.isFocused
                                    if (isPreMealFocused && !nowFocused) {
                                        val parsed = preMealText.toFloatOrNull()
                                        if (parsed == null || preMealText.isBlank()) {
                                            preMealText = ""
                                            onPreMealBgOptionalChange(null)
                                        } else {
                                            val clamped = parsed.coerceIn(2.0f, 25.0f)
                                            preMealText = "%.1f".format(clamped)
                                            onPreMealBgOptionalChange(clamped)
                                        }
                                    }
                                    isPreMealFocused = nowFocused
                                },
                        )
                    }
                    Text("mmol/L", style = MaterialTheme.typography.labelSmall, fontSize = 11.sp, color = HealthPalette.textMuted())
                }
            }

            // 紧凑型：日常生理状态轻标签（无边框直接填充，消除 48dp 默认空白）
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "当前生理状态 (选填多选)",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    color = HealthPalette.textSecondary(),
                )
                WrapChipRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalSpacing = 5.dp,
                    verticalSpacing = 5.dp,
                ) {
                    PhysiologicalStressTag.entries
                        .filter { it != PhysiologicalStressTag.NONE }
                        .forEach { tag ->
                            val selected = uiState.stressTags.contains(tag)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) brandGreen.copy(alpha = 0.16f) else HealthPalette.chipSurface())
                                    .clickable { onToggleStressTag(tag) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tag.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    color = if (selected) brandGreen else HealthPalette.textSecondary(),
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                }
            }

            if (uiState.focusPeriods.isNotEmpty()) {
                FocusPeriodRow(periods = uiState.focusPeriods, reminders = uiState.reminders)
            }
        }
    }
}

@Composable
private fun FocusPeriodRow(
    periods: List<FocusPeriod>,
    reminders: List<String>,
) {
    val peak = periods.maxByOrNull { it.bloodSugar } ?: return
    val color = when (peak.level) {
        FocusLevel.HIGH -> BandRed
        FocusLevel.ELEVATED -> BandOrange
        FocusLevel.LOW -> BandBlue
    }
    val cleanedReminders = remember(reminders) { FocusPeriodAnalyzer.cleanReminderLines(reminders) }
    val displayText = if (cleanedReminders.isNotEmpty()) {
        cleanedReminders.take(2).joinToString("\n")
    } else {
        when (peak.level) {
            FocusLevel.HIGH -> "峰值偏高，餐后 30 分钟可温和散步 15~20 分钟并注意补水。"
            FocusLevel.ELEVATED -> "预测略高于目标范围，建议先菜后饭、餐后适度慢走帮助平稳。"
            FocusLevel.LOW -> "存在偏低风险，留意心慌手抖或乏力信号，必要时及时补充快糖。"
        }
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_clock), null, tint = color, modifier = Modifier.size(13.dp))
                Text(
                    text = "关注窗口 ${peak.timeLabel} · 峰值预估 ${"%.1f".format(peak.bloodSugar)} mmol/L",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = color,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelSmall,
                color = HealthPalette.textSecondary(),
            )
        }
    }
}

// =========================================================================
// Layer 6：个人胰岛素参考区间色带与实际注射剂量回填 + 餐前/餐后胶囊切换
// =========================================================================

@Composable
private fun Layer6InsulinReferenceCard(
    band: InsulinBandResult?,
    insulinType: InsulinType,
    effectiveIcr: Float,
    actualInsulinDoseIU: Float?,
    insulinTiming: InsulinTiming,
    onInsulinTypeChange: (InsulinType) -> Unit,
    onActualInsulinDoseChange: (Float?) -> Unit,
    onInsulinTimingChange: (InsulinTiming) -> Unit,
) {
    var isDoseFocused by remember { mutableStateOf(false) }
    var doseInput by remember {
        mutableStateOf(actualInsulinDoseIU?.let { formatCleanCarb(it) } ?: "")
    }
    LaunchedEffect(actualInsulinDoseIU, isDoseFocused) {
        if (!isDoseFocused) {
            doseInput = actualInsulinDoseIU?.let { formatCleanCarb(it) } ?: ""
        }
    }
    val brandGreen = HealthPalette.brandGreen()

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_syringe), null, tint = BandBlue, modifier = Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "个人胰岛素参考区间",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = HealthPalette.textPrimary(),
                    )
                    Text(
                        text = "仅供核对碳水换算基线，不构成用药建议",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthPalette.textMuted(),
                    )
                }
            }

            // 四种剂型弹簧滑动切换（速效 / 短效 / 中效 / 长效）
            SpringSegmentedCapsule(
                items = InsulinType.entries,
                selectedItem = insulinType,
                labelSelector = { type ->
                    when (type) {
                        InsulinType.RAPID -> "速效"
                        InsulinType.SHORT -> "短效"
                        InsulinType.INTERMEDIATE -> "中效"
                        InsulinType.LONG -> "长效"
                    }
                },
                onSelect = onInsulinTypeChange,
                modifier = Modifier.fillMaxWidth(),
            )

            if (band != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "参考基线: ${"%.1f".format(band.baseIU)} 单位",
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        color = brandGreen,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "区间参考: ${"%.1f".format(band.minIU)} ~ ${"%.1f".format(band.maxIU)} IU · 碳水比 1:${formatCleanCarb(effectiveIcr)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = HealthPalette.textSecondary(),
                        maxLines = 1,
                    )
                }

                val totalSpan = (band.maxIU - band.minIU).coerceAtLeast(1e-6f)
                val blueRatio = ((band.blue.maxIU - band.blue.minIU) / totalSpan).coerceIn(0.05f, 0.85f)
                val greenRatio = ((band.green.maxIU - band.green.minIU) / totalSpan).coerceIn(0.05f, 0.85f)
                val b1 = (blueRatio * 0.7f).coerceIn(0f, 0.94f)
                val b2 = blueRatio.coerceIn(0f, 0.95f)
                val g1 = (blueRatio + greenRatio * 0.5f).coerceIn(0f, 0.97f)
                val g2 = (blueRatio + greenRatio).coerceIn(0f, 0.98f)

                val dynamicGradient = Brush.horizontalGradient(
                    0.0f to BandBlue,
                    b1 to BandBlue,
                    b2 to Color(0xFF14B8A6),
                    g1 to BandGreen,
                    g2 to BandOrange,
                    1.0f to BandRed,
                )
                val targetRatio = ((band.baseIU - band.minIU) / totalSpan).coerceIn(0.04f, 0.96f)
                val animatedRatio by animateFloatAsState(
                    targetValue = targetRatio,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "insulinCursor",
                )
                val actualDose = actualInsulinDoseIU?.takeIf { it > 0f }
                val actualRatioTarget = actualDose?.let { ((it - band.minIU) / totalSpan).coerceIn(0.04f, 0.96f) } ?: targetRatio
                val animatedActualRatio by animateFloatAsState(
                    targetValue = actualRatioTarget,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "actualInsulinCursor",
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(dynamicGradient),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val indicatorX = maxWidth * animatedRatio
                    Box(
                        modifier = Modifier
                            .offset(x = (indicatorX - 7.dp).coerceIn(2.dp, maxWidth - 16.dp))
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(HealthPalette.textPrimary()),
                        )
                    }

                    // 当填写实际注射剂量时，在色带上直接映射真实注射位置标签与标尺
                    if (actualDose != null) {
                        val actualX = maxWidth * animatedActualRatio
                        Box(
                            modifier = Modifier
                                .offset(x = (actualX - 18.dp).coerceIn(2.dp, (maxWidth - 40.dp).coerceAtLeast(2.dp)))
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFF111827).copy(alpha = 0.88f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "${formatCleanCarb(actualDose)}u",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontSize = 9.5.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (actualDose != null) {
                    Text(
                        text = "白点为推荐基线 ${"%.1f".format(band.baseIU)}u · 黑标为本餐实注 ${formatCleanCarb(actualDose)}u（点击下方体感反馈按 EMA 渐进收敛）",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = HealthPalette.textMuted(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BandMiniLegend(
                        color = BandBlue,
                        label = "低负荷",
                        rangeText = "${"%.1f".format(band.blue.minIU)}~${"%.1f".format(band.blue.maxIU)}u",
                        modifier = Modifier.weight(1f),
                    )
                    BandMiniLegend(
                        color = BandGreen,
                        label = "常规参考",
                        rangeText = "${"%.1f".format(band.green.minIU)}~${"%.1f".format(band.green.maxIU)}u",
                        modifier = Modifier.weight(1f),
                    )
                    BandMiniLegend(
                        color = BandRed,
                        label = "高负荷",
                        rangeText = "${"%.1f".format(band.red.minIU)}~${"%.1f".format(band.red.maxIU)}u",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider(color = HealthPalette.cardBorder(), thickness = 1.dp)

            // 实际注射剂量回填 + 餐前/餐后时机记忆胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "实际注射",
                        style = MaterialTheme.typography.labelMedium,
                        color = HealthPalette.textPrimary(),
                        fontWeight = FontWeight.Medium,
                    )
                    Box(
                        modifier = Modifier
                            .width(68.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(HealthPalette.chipSurface())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (doseInput.isEmpty()) {
                            Text("未填", style = MaterialTheme.typography.labelSmall, color = HealthPalette.textMuted())
                        }
                        BasicTextField(
                            value = doseInput,
                            onValueChange = { raw ->
                                val clean = sanitizeDecimalInput(raw)
                                doseInput = clean
                                if (clean.isEmpty()) {
                                    onActualInsulinDoseChange(null)
                                } else {
                                    clean.toFloatOrNull()?.let { onActualInsulinDoseChange(it) }
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelMedium.tabular().copy(
                                color = HealthPalette.textPrimary(),
                                fontWeight = FontWeight.SemiBold,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            cursorBrush = SolidColor(brandGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    val nowFocused = focusState.isFocused
                                    if (isDoseFocused && !nowFocused) {
                                        val parsed = doseInput.toFloatOrNull()
                                        if (parsed == null || doseInput.isBlank()) {
                                            doseInput = ""
                                            onActualInsulinDoseChange(null)
                                        } else {
                                            val clamped = parsed.coerceIn(0f, 80f)
                                            doseInput = formatCleanCarb(clamped)
                                            onActualInsulinDoseChange(clamped)
                                        }
                                    }
                                    isDoseFocused = nowFocused
                                },
                        )
                    }
                    Text("IU", style = MaterialTheme.typography.labelSmall, color = HealthPalette.textMuted())
                }

                // [餐前注射 | 餐后追加] 弹簧滑动胶囊切换（自动持久化偏好）
                SpringSegmentedCapsule(
                    items = InsulinTiming.entries,
                    selectedItem = insulinTiming,
                    labelSelector = { it.label },
                    onSelect = onInsulinTimingChange,
                    modifier = Modifier.width(156.dp),
                )
            }
        }
    }
}

@Composable
private fun BandMiniLegend(
    color: Color,
    label: String,
    rangeText: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = HealthPalette.textSecondary(),
                maxLines = 1,
            )
        }
        Text(
            text = rangeText,
            style = MaterialTheme.typography.labelSmall.tabular(),
            fontSize = 10.5.sp,
            color = HealthPalette.textMuted(),
            maxLines = 1,
        )
    }
}

// =========================================================================
// Layer 7：餐后 4~6 小时体感校准与可选血糖回填卡（严格排序：低 / 稳 / 高）
// =========================================================================

@Composable
private fun Layer7PostMealFeedbackCard(
    feedbackStatus: PostMealFeedbackStatus,
    actualPostMealBg: Float?,
    kUser: Float,
    effectiveIcr: Float,
    calibrationSummary: String?,
    onSubmitFeedback: (PostMealFeedbackStatus, Float?) -> Unit,
) {
    var isActualBgFocused by remember { mutableStateOf(false) }
    var actualBgText by remember {
        mutableStateOf(actualPostMealBg?.let { "%.1f".format(it) } ?: "")
    }
    LaunchedEffect(actualPostMealBg, isActualBgFocused) {
        if (!isActualBgFocused) {
            actualBgText = actualPostMealBg?.let { "%.1f".format(it) } ?: ""
        }
    }
    val brandGreen = HealthPalette.brandGreen()

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "餐后 4~6 小时状态校准",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = HealthPalette.textPrimary(),
                    )
                    Text(
                        text = "无需强求测指尖血；点选体感即可联合实际注射剂量反推个人敏感度系数",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthPalette.textMuted(),
                    )
                }
            }

            // 严格顺序：低 / 稳 / 高（无边框直接填充）
            val options = listOf(
                Triple(PostMealFeedbackStatus.LOW, "偏低", BandBlue),
                Triple(PostMealFeedbackStatus.STABLE, "平稳", brandGreen),
                Triple(PostMealFeedbackStatus.HIGH, "偏高", BandOrange),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { (status, title, accent) ->
                    val selected = feedbackStatus == status
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) accent.copy(alpha = 0.16f) else HealthPalette.chipSurface())
                            .clickable { onSubmitFeedback(status, actualBgText.toFloatOrNull()) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) accent else HealthPalette.textPrimary(),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }

            // 选填实测餐后血糖
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "实测餐后血糖 (选填)",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthPalette.textSecondary(),
                    )
                    Box(
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(HealthPalette.chipSurface())
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (actualBgText.isEmpty()) {
                            Text("可跳过", style = MaterialTheme.typography.labelSmall, color = HealthPalette.textMuted())
                        }
                        BasicTextField(
                            value = actualBgText,
                            onValueChange = { raw ->
                                actualBgText = sanitizeDecimalInput(raw)
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.tabular().copy(
                                color = HealthPalette.textPrimary(),
                                fontWeight = FontWeight.SemiBold,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            cursorBrush = SolidColor(brandGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    isActualBgFocused = focusState.isFocused
                                },
                        )
                    }
                    Text("mmol/L", style = MaterialTheme.typography.labelSmall, color = HealthPalette.textMuted())
                }

                if (actualBgText.toFloatOrNull() != null) {
                    TextButton(
                        onClick = {
                            val targetStatus = if (feedbackStatus == PostMealFeedbackStatus.PENDING) {
                                PostMealFeedbackStatus.STABLE
                            } else {
                                feedbackStatus
                            }
                            onSubmitFeedback(targetStatus, actualBgText.toFloatOrNull())
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("带实测重校", style = MaterialTheme.typography.labelSmall, color = brandGreen, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (feedbackStatus != PostMealFeedbackStatus.PENDING || !calibrationSummary.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = brandGreen.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, brandGreen.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = (calibrationSummary ?: "已记录本餐反馈 (${feedbackStatus.label})") +
                            " · 当前 k=${"%.2f".format(kUser)} · ICR 1:${formatCleanCarb(effectiveIcr)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = brandGreen,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SaveBottomBar(
    isSaving: Boolean,
    isSaved: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Button(
            onClick = onClick,
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = HealthPalette.brandGreen(),
                contentColor = Color.White,
            ),
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
                Spacer(Modifier.width(8.dp))
                Text("正在持久化保存...", color = Color.White, fontWeight = FontWeight.SemiBold)
            } else {
                Icon(painterResource(LucideR.drawable.lucide_ic_save), contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isSaved) "更新并保留校准记录" else "保存记录至健康档案",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

// =========================================================================
// 内部工具函数
// =========================================================================

private data class CategoryTagStyle(
    val label: String,
    @param:DrawableRes val iconRes: Int,
    val textColor: Color,
    val bgColor: Color,
    val borderColor: Color,
)

@Composable
private fun categoryStyle(category: FoodCategory): CategoryTagStyle {
    return when (category) {
        FoodCategory.STAPLE -> CategoryTagStyle(
            label = "主食",
            iconRes = LucideR.drawable.lucide_ic_wheat,
            textColor = HealthPalette.stapleText(),
            bgColor = HealthPalette.stapleBg(),
            borderColor = HealthPalette.stapleBorder(),
        )
        FoodCategory.MEAT -> CategoryTagStyle(
            label = "荤菜",
            iconRes = LucideR.drawable.lucide_ic_beef,
            textColor = HealthPalette.proteinText(),
            bgColor = HealthPalette.proteinBg(),
            borderColor = HealthPalette.proteinBorder(),
        )
        FoodCategory.VEGETABLE -> CategoryTagStyle(
            label = "素菜",
            iconRes = LucideR.drawable.lucide_ic_leaf,
            textColor = HealthPalette.vegetableText(),
            bgColor = HealthPalette.vegetableBg(),
            borderColor = HealthPalette.vegetableBorder(),
        )
    }
}

private fun computeIngredientDirectCarbs(
    ingredient: Ingredient,
    carbMap: Map<String, Float>,
): Float {
    ingredient.carbsG?.let { if (it >= 0f) return it }
    val localPer100g = BuiltInCarbFallback.lookup(ingredient.name)
        ?: BuiltInCarbFallback.lookup(ingredient.nameEn ?: "")
        ?: carbMap[ingredient.name]
        ?: 0f
    return (localPer100g * ingredient.weightG / 100f).coerceAtLeast(0f)
}

private fun formatCleanCarb(value: Float): String {
    val safe = value.coerceAtLeast(0f)
    return if (kotlin.math.abs(safe - safe.roundToInt()) < 0.05f) {
        "${safe.roundToInt()}"
    } else {
        "%.1f".format(safe)
    }
}

@Composable
private fun WrapChipRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: androidx.compose.ui.unit.Dp = 6.dp,
    verticalSpacing: androidx.compose.ui.unit.Dp = 6.dp,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier,
    ) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE

        val rows = mutableListOf<List<Placeable>>()
        val rowWidths = mutableListOf<Int>()
        val rowHeights = mutableListOf<Int>()

        var currentRow = mutableListOf<Placeable>()
        var currentWidth = 0
        var currentHeight = 0

        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        for (measurable in measurables) {
            val placeable = measurable.measure(childConstraints)
            val neededWidth = if (currentRow.isEmpty()) placeable.width else currentWidth + hGap + placeable.width
            if (currentRow.isNotEmpty() && neededWidth > maxWidth) {
                rows.add(currentRow)
                rowWidths.add(currentWidth)
                rowHeights.add(currentHeight)
                currentRow = mutableListOf(placeable)
                currentWidth = placeable.width
                currentHeight = placeable.height
            } else {
                currentRow.add(placeable)
                currentWidth = neededWidth
                currentHeight = maxOf(currentHeight, placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowWidths.add(currentWidth)
            rowHeights.add(currentHeight)
        }

        val totalWidth = if (constraints.hasFixedWidth) {
            constraints.maxWidth
        } else {
            (rowWidths.maxOrNull() ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        }
        val totalHeight = if (rows.isEmpty()) {
            0
        } else {
            rowHeights.sum() + vGap * (rows.size - 1)
        }.coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(totalWidth, totalHeight) {
            var y = 0
            rows.forEachIndexed { rowIdx, row ->
                var x = 0
                row.forEach { placeable ->
                    placeable.placeRelative(x, y)
                    x += placeable.width + hGap
                }
                y += rowHeights[rowIdx] + vGap
            }
        }
    }
}
