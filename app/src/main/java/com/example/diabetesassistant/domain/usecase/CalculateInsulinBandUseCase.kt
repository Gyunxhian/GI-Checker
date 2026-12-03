package com.example.diabetesassistant.domain.usecase

import com.example.diabetesassistant.data.model.InsulinType
import com.example.diabetesassistant.domain.algorithm.AlgorithmConstants
import com.example.diabetesassistant.domain.algorithm.InsulinBandCalculator
import com.example.diabetesassistant.domain.algorithm.InsulinBandResult
import javax.inject.Inject

/**
 * Step 6 胰岛素参考色带计算用例。
 */
class CalculateInsulinBandUseCase @Inject constructor(
    private val insulinBandCalculator: InsulinBandCalculator,
) {
    operator fun invoke(
        insulinType: InsulinType,
        totalCarbIntake: Float,
        carbRatioFactor: Float = AlgorithmConstants.CARB_RATIO_FACTOR_DEFAULT,
        stressFactor: Float = 1.0f,
    ): InsulinBandResult {
        return insulinBandCalculator.calculate(insulinType, totalCarbIntake, carbRatioFactor, stressFactor)
    }
}
