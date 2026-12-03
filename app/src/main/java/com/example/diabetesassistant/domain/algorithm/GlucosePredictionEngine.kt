package com.example.diabetesassistant.domain.algorithm

import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.exp
import kotlin.math.pow

/**
 * 极简个性化餐后血糖增量 (ΔG) 预测与双闭环敏感度反推校准引擎
 *
 * 融合以下核心临床与数学规范：
 * 1. 主食核心升糖权重（w_staple = 1.0），非主食依脂肪/蛋白阻尼权重（w_other in [0.30, 0.60]）；
 * 2. 脂肪/蛋白调节胃排空达峰时间 t_peak；
 * 3. Gamma 峰值形式 ΔG(t) = A * (t/t_peak)^α * exp(α * (1 - t/t_peak)) + 置信区间带；
 * 4. 宽范围临床参数覆盖（k_user in [0.30, 3.50], carbRatioFactor in [0.25, 3.00] 覆盖 1:3~1:36 ICR）；
 * 5. 实际注射剂量 D_actual + 餐后 4~6h 反馈（低/稳/高）联合反推 EMA 校准（无需强制测指尖血糖）。
 */
@Singleton
class GlucosePredictionEngine @Inject constructor() {

    /**
     * 基于年龄、体重与糖尿病分型冷启动个人敏感度系数 k_user。
     */
    fun coldStartKUser(
        age: Int? = null,
        weightKg: Float? = null,
        diabetesType: String? = null,
    ): Float {
        var k = 1.0f
        if (age != null) {
            k += when {
                age >= 60 -> 0.12f
                age >= 45 -> 0.05f
                age in 1..25 -> -0.05f
                else -> 0f
            }
        }
        if (weightKg != null && weightKg > 0f) {
            k += when {
                weightKg >= 85f -> 0.18f
                weightKg >= 75f -> 0.08f
                weightKg <= 52f -> -0.10f
                else -> 0f
            }
        }
        val type = diabetesType?.trim()?.lowercase() ?: ""
        if (type.contains("2型") || type.contains("type 2")) {
            k += 0.08f
        } else if (type.contains("妊娠") || type.contains("gdm")) {
            k += 0.10f
        }
        return k.coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
    }

    /**
     * 根据系统时间戳自动映射进餐时段生理权重（0 输入覆盖黎明现象）。
     */
    fun timeOfDayWeight(timestampMillis: Long = System.currentTimeMillis()): Float {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return when (minuteOfDay) {
            in 300 until 630 -> 1.15f   // 05:00 ~ 10:30 早餐时段（黎明现象）
            in 630 until 990 -> 1.00f   // 10:30 ~ 16:30 午餐时段
            else -> 1.05f               // 晚餐及加餐时段
        }
    }

    /**
     * 计算餐后 0~239 分钟 ΔG 预测曲线、绝对参照曲线及动态置信区间阴影带。
     */
    fun predict(
        stapleCarbsG: Float,
        otherCarbsG: Float,
        fatG: Float = 0f,
        proteinG: Float = 0f,
        giAvg: Float,
        kUser: Float = AlgorithmConstants.K_USER_DEFAULT,
        carbRatioFactor: Float = AlgorithmConstants.CARB_RATIO_FACTOR_DEFAULT,
        mealTimestampMillis: Long = System.currentTimeMillis(),
        stressTags: Set<PhysiologicalStressTag> = emptySet(),
        confidence: EstimateConfidence = EstimateConfidence.MEDIUM,
        preMealBg: Float? = null,
        actualInsulinDoseIU: Float? = null,
        pointCount: Int = AlgorithmConstants.BLOOD_SUGAR_POINT_COUNT,
    ): BloodSugarPrediction {
        val safeStaple = maxOf(0f, stapleCarbsG)
        val safeOther = maxOf(0f, otherCarbsG)
        val safeFat = maxOf(0f, fatG)
        val safeProtein = maxOf(0f, proteinG)
        val safeGi = giAvg.coerceIn(0f, 100f)
        val safeK = kUser.coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
        val wTime = timeOfDayWeight(mealTimestampMillis)
        val wTag = PhysiologicalStressTag.combinedFactor(stressTags)

        // 脂肪与蛋白阻尼降低非主食碳水升糖权重 w_other in [0.30, 0.60]
        val wOther = (0.55f - safeFat * 0.005f - safeProtein * 0.004f).coerceIn(0.30f, 0.60f)
        val glEffective = safeStaple * 1.0f + safeOther * wOther

        // 达峰时间与形状参数 α（高 GI 达峰早、低 GI 延缓；脂肪与蛋白后推胃排空）
        val basePeakMin = 85f - (safeGi / 100f) * 35f // GI=80 -> ~57min; GI=30 -> ~74min
        val tPeak = (basePeakMin + safeFat * 0.35f + safeProtein * 0.15f).coerceIn(40f, 140f)
        val alpha = (3.0f - (safeGi / 100f) * 1.3f).coerceIn(1.3f, 3.0f)

        // 若用户输入实际注射剂量，适度体现外源胰岛素对峰值幅度的平抑（安全钳位防止虚假归零）
        val totalCarbs = safeStaple + safeOther
        val effectiveIcr = (AlgorithmConstants.CARB_RATIO * carbRatioFactor.coerceIn(
            AlgorithmConstants.CARB_RATIO_FACTOR_MIN,
            AlgorithmConstants.CARB_RATIO_FACTOR_MAX,
        )).coerceIn(3.0f, 36.0f)
        val referenceDose = if (totalCarbs > 0f) totalCarbs / effectiveIcr else 0f
        val stressAdjustedRefDose = referenceDose * wTag
        val insulinDamping = if (actualInsulinDoseIU != null && actualInsulinDoseIU > 0f && stressAdjustedRefDose > 0f) {
            val coverageRatio = actualInsulinDoseIU / stressAdjustedRefDose
            (1.12f - 0.32f * coverageRatio).coerceIn(0.55f, 1.15f)
        } else {
            1.0f
        }

        // 峰值增量 A (mmol/L)
        val peakAmplitude = glEffective * (safeGi / 100f) * AlgorithmConstants.BLOOD_SUGAR_CONVERSION_K *
            safeK * wTime * wTag * insulinDamping

        val bandHalf = confidence.bandHalfWidth
        val baselineBg = preMealBg?.coerceIn(2.0f, 25.0f) ?: AlgorithmConstants.DEFAULT_BLOOD_SUGAR_START

        val points = (0 until pointCount).map { minute ->
            val factor = normalizedPeakGamma(minute.toFloat(), tPeak, alpha)
            val dg = peakAmplitude * factor
            val dgLower = (dg * (1f - bandHalf)).coerceAtLeast(0f)
            val dgUpper = (dg * (1f + bandHalf)).coerceAtLeast(0f)
            BloodSugarPoint(
                minute = minute,
                bloodSugar = baselineBg + dg,
                deltaG = dg,
                deltaGLower = dgLower,
                deltaGUpper = dgUpper,
                bloodSugarLower = baselineBg + dgLower,
                bloodSugarUpper = baselineBg + dgUpper,
            )
        }

        val peakPoint = points.maxByOrNull { it.deltaG } ?: BloodSugarPoint(0, baselineBg)
        return BloodSugarPrediction(
            points = points,
            gammaParams = GammaParams(a = alpha, b = tPeak / alpha),
            peakMinute = peakPoint.minute,
            peakBloodSugar = peakPoint.bloodSugar,
            peakDeltaG = peakPoint.deltaG,
            peakDeltaGLower = peakPoint.deltaGLower,
            peakDeltaGUpper = peakPoint.deltaGUpper,
            confidence = confidence,
            effectiveGl = glEffective,
            mealTimeWeight = wTime,
        )
    }

    /**
     * 归一化峰值 Gamma 吸收方程：
     * f(t) = (t / t_peak)^α * exp(α * (1 - t / t_peak))
     * 在 t = t_peak 处恒等于 1.0。
     */
    fun normalizedPeakGamma(minute: Float, tPeak: Float, alpha: Float): Float {
        if (minute <= 0f || tPeak <= 0f) return 0f
        val r = minute / tPeak
        val value = r.pow(alpha) * exp(alpha * (1f - r))
        return if (value.isNaN() || value.isInfinite()) 0f else value.coerceIn(0f, 1.2f)
    }

    /**
     * 闭环反推校准器：
     * 统一融合“可选实测血糖”、“实际注射剂量 D_actual”与“餐后 4~6h 离散状态（低/稳/高）”：
     * 1. 若有实测餐后血糖 + 餐前血糖：精确计算 ΔG_actual / ΔG_pred 并按 EMA 更新 k_user 与参考带；
     * 2. 若无实测血糖，但有实际注射剂量 D_actual + 状态（低/稳/高）：直接以 ICR_obs = carbs / D_actual 反推；
     * 3. 若仅点击了（低/稳/高）：按温和离散步长更新 k_user 与参考带。
     */
    fun calibrateFromFeedback(
        currentKUser: Float,
        currentCarbRatioFactor: Float,
        totalCarbIntake: Float,
        predictedPeakDeltaG: Float,
        preMealBg: Float? = null,
        actualInsulinDoseIU: Float? = null,
        feedbackStatus: PostMealFeedbackStatus,
        actualPostMealBg: Float? = null,
        stressFactor: Float = 1.0f,
    ): CalibrationResult {
        val oldK = currentKUser.coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
        val oldFactor = currentCarbRatioFactor.coerceIn(
            AlgorithmConstants.CARB_RATIO_FACTOR_MIN,
            AlgorithmConstants.CARB_RATIO_FACTOR_MAX,
        )
        val safeStress = stressFactor.coerceIn(0.65f, 1.60f)
        val eta = AlgorithmConstants.EMA_LEARNING_RATE
        val icrOld = (AlgorithmConstants.CARB_RATIO * oldFactor).coerceIn(3.0f, 36.0f)
        val dRef = if (totalCarbIntake > 0f) totalCarbIntake / icrOld else 0f
        val restingActualDoseIU = actualInsulinDoseIU?.takeIf { it > 0f }?.div(safeStress)

        var newK = oldK
        var newFactor = oldFactor
        val summary: String

        // 路径 A：可选实测血糖可用（最高精度 EMA）
        if (actualPostMealBg != null && actualPostMealBg > 0f && preMealBg != null && preMealBg > 0f) {
            val deltaActual = (actualPostMealBg - preMealBg).coerceAtLeast(0.1f)
            val predPeak = maxOf(0.5f, predictedPeakDeltaG)
            val ratio = (deltaActual / predPeak).coerceIn(
                AlgorithmConstants.EMA_STEP_MIN_RATIO,
                AlgorithmConstants.EMA_STEP_MAX_RATIO,
            )
            newK = ((1f - eta) * oldK + eta * (oldK * ratio))
                .coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)

            newFactor = when {
                actualPostMealBg <= AlgorithmConstants.LOW_BLOOD_SUGAR_THRESHOLD || feedbackStatus == PostMealFeedbackStatus.LOW ->
                    (oldFactor * 1.10f)
                actualPostMealBg >= AlgorithmConstants.HIGH_BLOOD_SUGAR_THRESHOLD || feedbackStatus == PostMealFeedbackStatus.HIGH ->
                    (oldFactor * 0.93f)
                restingActualDoseIU != null && restingActualDoseIU > 0f && totalCarbIntake > 0f -> {
                    val obsFactor = (totalCarbIntake / restingActualDoseIU / AlgorithmConstants.CARB_RATIO)
                        .coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)
                    val clampedObs = obsFactor.coerceIn(oldFactor * 0.82f, oldFactor * 1.18f)
                    (1f - eta) * oldFactor + eta * clampedObs
                }
                else -> oldFactor
            }.coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)

            summary = "已结合实测血糖校准个人敏感度与参考区间"
        }
        // 路径 B：核心日常场景 — 无实测血糖，凭“实际注射剂量 + 餐后 4~6h 低/稳/高”结合生理应激系数闭环反推
        else if (restingActualDoseIU != null && restingActualDoseIU > 0f && totalCarbIntake > 0f) {
            val icrObs = totalCarbIntake / restingActualDoseIU
            val obsFactor = (icrObs / AlgorithmConstants.CARB_RATIO)
                .coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)
            val doseVsRef = if (dRef > 0f) {
                (restingActualDoseIU / dRef).coerceIn(0.45f, 2.20f)
            } else {
                1.0f
            }
            val boundedDoseRatio = doseVsRef.coerceIn(
                AlgorithmConstants.EMA_STEP_MIN_RATIO,
                AlgorithmConstants.EMA_STEP_MAX_RATIO,
            )

            when (feedbackStatus) {
                PostMealFeedbackStatus.STABLE -> {
                    // 真实剂量保持平稳 -> 静息 ICR 向观测值收敛，并同步反推敏感度 k_user
                    val clampedObs = obsFactor.coerceIn(oldFactor * 0.82f, oldFactor * 1.18f)
                    newFactor = ((1f - eta) * oldFactor + eta * clampedObs)
                        .coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)
                    newK = ((1f - eta) * oldK + eta * (oldK * boundedDoseRatio))
                        .coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
                    summary = "已依当餐实注与平稳反馈更新本餐校准基线"
                }
                PostMealFeedbackStatus.LOW -> {
                    // 区分过量追加导致的偏低（不误降 k_user）与常规剂量下的偏低（下调 k_user）
                    val targetFactor = if (doseVsRef > 1.15f) {
                        oldFactor * 1.10f
                    } else {
                        (obsFactor * 1.12f).coerceIn(oldFactor * 1.03f, oldFactor * 1.18f)
                    }
                    newFactor = ((1f - eta) * oldFactor + eta * targetFactor)
                        .coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)
                    newK = if (doseVsRef > 1.15f) {
                        oldK
                    } else {
                        ((1f - eta) * oldK + eta * (oldK * 0.88f))
                            .coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
                    }
                    summary = "已记录偏低反馈，参考区间已保守调高(减少剂量)"
                }
                PostMealFeedbackStatus.HIGH -> {
                    // 实际剂量下仍偏高 -> 收紧 ICR 倍率，并在非欠注场景上调 k_user
                    val targetFactor = (obsFactor * 0.90f).coerceIn(oldFactor * 0.82f, oldFactor * 0.97f)
                    newFactor = ((1f - eta) * oldFactor + eta * targetFactor)
                        .coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)
                    val kTarget = if (doseVsRef < 0.85f) oldK * 1.04f else oldK * maxOf(1.12f, boundedDoseRatio)
                    newK = ((1f - eta) * oldK + eta * kTarget)
                        .coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
                    summary = "已记录偏高反馈，敏感度与参考区间已同步上调"
                }
                PostMealFeedbackStatus.PENDING -> {
                    summary = "等待餐后 4~6 小时回访确认"
                }
            }
        }
        // 路径 C：未记录注射剂量，仅根据 4~6h 离散状态微调
        else {
            when (feedbackStatus) {
                PostMealFeedbackStatus.LOW -> {
                    newK = ((1f - eta) * oldK + eta * (oldK * 0.90f))
                        .coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
                    newFactor = ((1f - eta) * oldFactor + eta * (oldFactor * 1.08f))
                        .coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)
                    summary = "已记录偏低状态，敏感度与参考区间已保守回调"
                }
                PostMealFeedbackStatus.STABLE -> {
                    summary = "本餐表现平稳，维持当前校准基线"
                }
                PostMealFeedbackStatus.HIGH -> {
                    newK = ((1f - eta) * oldK + eta * (oldK * 1.08f))
                        .coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
                    newFactor = ((1f - eta) * oldFactor + eta * (oldFactor * 0.94f))
                        .coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)
                    summary = "已记录偏高状态，敏感度与参考区间已上调"
                }
                PostMealFeedbackStatus.PENDING -> {
                    summary = "等待餐后 4~6 小时回访确认"
                }
            }
        }

        val effectiveIcr = (AlgorithmConstants.CARB_RATIO * newFactor).coerceIn(3.0f, 36.0f)
        return CalibrationResult(
            newKUser = newK,
            newCarbRatioFactor = newFactor,
            effectiveIcr = effectiveIcr,
            summaryText = summary,
        )
    }
}
