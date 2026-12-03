package com.example.diabetesassistant.domain.algorithm

import com.example.diabetesassistant.data.model.FoodCategory
import com.example.diabetesassistant.data.model.InsulinType

/**
 * 原料碳水详情。
 */
data class IngredientCarbDetail(
    val name: String,
    val category: String,
    val weightG: Float,
    val cookingMethod: String,
    val giValue: Float,
    val baseCarbsPer100g: Float,
    val cookingCorrectionPer100g: Float,
    val combinedCarbsPer100g: Float,
    val totalCarbsG: Float,
) {
    val foodCategory: FoodCategory
        get() = FoodCategory.from(category, name)
}

/**
 * 分类分组摘要。
 */
data class CategoryCarbSummary(
    val totalCarbsG: Float,
    val totalWeightG: Float,
    val carbsPerGram: Float,
)

/**
 * 菜品总碳水三元组分摘要（211 控糖模型：主食、蔬菜、荤菜）。
 */
data class MealCarbSummary(
    val staple: CategoryCarbSummary = CategoryCarbSummary(0f, 0f, 0f),
    val vegetable: CategoryCarbSummary = CategoryCarbSummary(0f, 0f, 0f),
    val meat: CategoryCarbSummary = CategoryCarbSummary(0f, 0f, 0f),
    val totalWeightG: Float = 0f,
    val totalCarbsG: Float = 0f,
)

/**
 * Gamma 参数。
 */
data class GammaParams(
    val a: Float,
    val b: Float,
)

/**
 * 估重置信度等级（驱动前端 ΔG 阴影带半宽）。
 */
enum class EstimateConfidence(
    val label: String,
    val bandHalfWidth: Float,
) {
    HIGH("高置信度", 0.10f),
    MEDIUM("中置信度", 0.15f),
    LOW("低置信度", 0.25f);

    companion object {
        fun from(raw: String?): EstimateConfidence {
            val s = raw?.trim()?.lowercase() ?: return MEDIUM
            return when {
                s.contains("high") || s.contains("高") -> HIGH
                s.contains("low") || s.contains("低") -> LOW
                else -> MEDIUM
            }
        }
    }
}

/**
 * 日常生理影响轻标签（基于内分泌与 Zeevi 2015 研究；UI 中严禁暴露内部倍率）。
 */
enum class PhysiologicalStressTag(
    val label: String,
    val internalFactor: Float,
) {
    NONE("正常状态", 1.00f),
    ILLNESS("生病/发热", 1.25f),
    HIGH_STRESS("高压力/焦虑", 1.15f),
    SLEEP_DEPRIVATION("熬夜/缺觉", 1.20f),
    EXERCISE("刚运动完", 0.80f),
    HORMONAL("生理期/孕期", 1.15f),
    ALCOHOL("饮酒后", 0.85f),
    STEROID_MEDS("使用激素药", 1.35f);

    companion object {
        fun combinedFactor(tags: Set<PhysiologicalStressTag>): Float {
            val active = tags.filter { it != NONE }
            if (active.isEmpty()) return 1.0f
            var factor = 1.0f
            for (tag in active) {
                factor *= tag.internalFactor
            }
            return factor.coerceIn(0.65f, 1.85f)
        }
    }
}

/**
 * 实际胰岛素注射时机偏好（记忆持久化）。
 */
enum class InsulinTiming(val label: String) {
    PRE_MEAL("餐前注射"),
    POST_MEAL("餐后追加");

    companion object {
        fun from(raw: String?): InsulinTiming {
            return if (raw == POST_MEAL.name) POST_MEAL else PRE_MEAL
        }
    }
}

/**
 * 餐后 4~6 小时回访反馈状态（严格按 低 / 稳 / 高 顺序）。
 */
enum class PostMealFeedbackStatus(val label: String) {
    PENDING("待回访确认"),
    LOW("偏低"),
    STABLE("平稳"),
    HIGH("偏高");

    companion object {
        fun from(raw: String?): PostMealFeedbackStatus {
            return entries.firstOrNull { it.name == raw } ?: PENDING
        }
    }
}

/**
 * 血糖曲线点（兼容绝对血糖与 ΔG 增量上下界）。
 */
data class BloodSugarPoint(
    val minute: Int,
    val bloodSugar: Float,
    val deltaG: Float = 0f,
    val deltaGLower: Float = 0f,
    val deltaGUpper: Float = 0f,
    val bloodSugarLower: Float = bloodSugar,
    val bloodSugarUpper: Float = bloodSugar,
)

/**
 * 血糖预测结果。
 */
data class BloodSugarPrediction(
    val points: List<BloodSugarPoint>,
    val gammaParams: GammaParams,
    val peakMinute: Int,
    val peakBloodSugar: Float,
    val peakDeltaG: Float = 0f,
    val peakDeltaGLower: Float = 0f,
    val peakDeltaGUpper: Float = 0f,
    val confidence: EstimateConfidence = EstimateConfidence.MEDIUM,
    val effectiveGl: Float = 0f,
    val mealTimeWeight: Float = 1.0f,
)

/**
 * 胰岛素参考色带分段。
 */
data class InsulinBandSegment(
    val minIU: Float,
    val maxIU: Float,
    val widthRatio: Float,
)

/**
 * 胰岛素参考色带结果（非处方建议，仅个人参照基线）。
 */
data class InsulinBandResult(
    val insulinType: InsulinType,
    val minIU: Float,
    val maxIU: Float,
    val baseIU: Float,
    val blue: InsulinBandSegment,
    val green: InsulinBandSegment,
    val red: InsulinBandSegment,
    val effectiveCarbRatio: Float = AlgorithmConstants.CARB_RATIO,
)

/**
 * 双闭环敏感度与参考带校准结果。
 */
data class CalibrationResult(
    val newKUser: Float,
    val newCarbRatioFactor: Float,
    val effectiveIcr: Float,
    val summaryText: String,
)

/**
 * 重点关注等级。
 */
enum class FocusLevel {
    HIGH,
    ELEVATED,
    LOW,
}

/**
 * 重点关注时段。
 */
data class FocusPeriod(
    val timeLabel: String,
    val hourAfterMeal: Float,
    val bloodSugar: Float,
    val level: FocusLevel,
)
