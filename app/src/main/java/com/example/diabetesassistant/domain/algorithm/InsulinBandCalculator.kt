package com.example.diabetesassistant.domain.algorithm

import com.example.diabetesassistant.data.model.InsulinRangeConstants
import com.example.diabetesassistant.data.model.InsulinType
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min

/**
 * 胰岛素参考色带计算器（支持个体化 carbRatioFactor 动态校准，仅提供个人参考底数）。
 */
class InsulinBandCalculator @Inject constructor() {
    /**
     * Step 6：计算动态校准与当前生理状态联动后的三段胰岛素参考色带。
     */
    fun calculate(
        insulinType: InsulinType,
        totalCarbIntake: Float,
        carbRatioFactor: Float = AlgorithmConstants.CARB_RATIO_FACTOR_DEFAULT,
        stressFactor: Float = 1.0f,
    ): InsulinBandResult {
        val range = InsulinRangeConstants.byType(insulinType)
        val minIU = range.minIU
        val maxIU = range.maxIU
        val safeFactor = carbRatioFactor.coerceIn(
            AlgorithmConstants.CARB_RATIO_FACTOR_MIN,
            AlgorithmConstants.CARB_RATIO_FACTOR_MAX,
        )
        val safeStress = stressFactor.coerceIn(0.65f, 1.85f)
        val restingRatio = (AlgorithmConstants.CARB_RATIO * safeFactor).coerceIn(3.0f, 36.0f)
        // 生病/焦虑/激素等应激状态增大胰岛素抵抗 -> 有效 ICR 收紧、参考基线升高；刚运动完/饮酒提高敏感度 -> 参考基线下降
        val effectiveRatio = (restingRatio / safeStress).coerceIn(3.0f, 36.0f)
        val baseIU = (maxOf(0f, totalCarbIntake) / effectiveRatio).coerceIn(minIU, maxIU)

        val blueEnd = max(minIU, min(maxIU, baseIU * 0.7f))
        val greenEnd = max(blueEnd, min(maxIU, baseIU * 1.3f))
        val totalSpan = (maxIU - minIU).coerceAtLeast(1e-6f)

        val blue = InsulinBandSegment(
            minIU = minIU,
            maxIU = blueEnd,
            widthRatio = (blueEnd - minIU) / totalSpan,
        )
        val green = InsulinBandSegment(
            minIU = blueEnd,
            maxIU = greenEnd,
            widthRatio = (greenEnd - blueEnd) / totalSpan,
        )
        val red = InsulinBandSegment(
            minIU = greenEnd,
            maxIU = maxIU,
            widthRatio = (maxIU - greenEnd) / totalSpan,
        )

        return InsulinBandResult(
            insulinType = insulinType,
            minIU = minIU,
            maxIU = maxIU,
            baseIU = baseIU,
            blue = blue,
            green = green,
            red = red,
            effectiveCarbRatio = effectiveRatio,
        )
    }
}
