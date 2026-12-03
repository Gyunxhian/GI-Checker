package com.example.diabetesassistant.domain.algorithm

import com.example.diabetesassistant.data.model.BoundingBox
import com.example.diabetesassistant.data.model.InsulinType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class GlucosePredictionEngineTest {

    private val engine = GlucosePredictionEngine()
    private val insulinBandCalculator = InsulinBandCalculator()

    @Test
    fun clinicalBounds_coverFullClinicalIcrAndSensitivitySpectrum() {
        // K_USER covers [0.30, 3.50] (>11x physiological spread per Zeevi 2015)
        assertEquals(0.30f, AlgorithmConstants.K_USER_MIN, 0.001f)
        assertEquals(3.50f, AlgorithmConstants.K_USER_MAX, 0.001f)
        // CARB_RATIO_FACTOR covers [0.25, 3.00] -> 1:3 (3g/IU) to 1:36 (36g/IU)
        assertEquals(0.25f, AlgorithmConstants.CARB_RATIO_FACTOR_MIN, 0.001f)
        assertEquals(3.00f, AlgorithmConstants.CARB_RATIO_FACTOR_MAX, 0.001f)

        val resistantBand = insulinBandCalculator.calculate(
            insulinType = InsulinType.RAPID,
            totalCarbIntake = 60f,
            carbRatioFactor = 0.25f, // 1:3 -> 3g/IU -> 20 IU
        )
        assertEquals(3.0f, resistantBand.effectiveCarbRatio, 0.01f)
        assertEquals(20.0f, resistantBand.baseIU, 0.01f)

        val sensitiveBand = insulinBandCalculator.calculate(
            insulinType = InsulinType.RAPID,
            totalCarbIntake = 60f,
            carbRatioFactor = 3.00f, // 1:36 -> 36g/IU -> 1.67 IU
        )
        assertEquals(36.0f, sensitiveBand.effectiveCarbRatio, 0.01f)
        assertEquals(60f / 36f, sensitiveBand.baseIU, 0.01f)
    }

    @Test
    fun predict_stapleDominatesOverNonStaple_andFatDelaysPeak() {
        val noonCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 30)
        }.timeInMillis

        val stapleOnly = engine.predict(
            stapleCarbsG = 50f,
            otherCarbsG = 0f,
            fatG = 2f,
            proteinG = 4f,
            giAvg = 75f,
            mealTimestampMillis = noonCal,
        )
        val vegOnly = engine.predict(
            stapleCarbsG = 0f,
            otherCarbsG = 50f,
            fatG = 2f,
            proteinG = 4f,
            giAvg = 75f,
            mealTimestampMillis = noonCal,
        )
        assertTrue("Staple carbs must produce larger ΔG than non-staple carbs",
            stapleOnly.peakDeltaG > vegOnly.peakDeltaG)

        val highFatMeal = engine.predict(
            stapleCarbsG = 50f,
            otherCarbsG = 10f,
            fatG = 45f,
            proteinG = 30f,
            giAvg = 75f,
            mealTimestampMillis = noonCal,
        )
        assertTrue("High fat/protein must delay peak time (gastric emptying)",
            highFatMeal.peakMinute > stapleOnly.peakMinute)
    }

    @Test
    fun predict_confidenceControlsEnvelopeWidth_andMorningDawnWeightApplies() {
        val morningMillis = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 7)
            set(Calendar.MINUTE, 30)
        }.timeInMillis
        val noonMillis = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 30)
        }.timeInMillis

        val morningPred = engine.predict(
            stapleCarbsG = 45f, otherCarbsG = 5f, giAvg = 70f,
            mealTimestampMillis = morningMillis,
            confidence = EstimateConfidence.HIGH,
        )
        val noonPred = engine.predict(
            stapleCarbsG = 45f, otherCarbsG = 5f, giAvg = 70f,
            mealTimestampMillis = noonMillis,
            confidence = EstimateConfidence.LOW,
        )

        assertTrue("Morning should apply 1.15 dawn phenomenon weight",
            morningPred.peakDeltaG > noonPred.peakDeltaG)

        val highSpread = morningPred.peakDeltaGUpper - morningPred.peakDeltaGLower
        val lowSpread = noonPred.peakDeltaGUpper - noonPred.peakDeltaGLower
        assertTrue("Low confidence band must be wider than high confidence",
            lowSpread / noonPred.peakDeltaG > highSpread / morningPred.peakDeltaG)
    }

    @Test
    fun calibrateFromFeedback_backCalculatesFromActualDoseAndStableOutcome_withoutBgMeter() {
        // User eats 60g carbs. Norm ICR=12 -> ref dose = 5.0 IU.
        // User injects 8.0 IU (experienced resistant user) and 5h later taps STABLE!
        // System must pull carbRatioFactor DOWN (tighter ICR) & kUser UP without needing G_actual.
        val res = engine.calibrateFromFeedback(
            currentKUser = 1.0f,
            currentCarbRatioFactor = 1.0f,
            totalCarbIntake = 60f,
            predictedPeakDeltaG = 2.5f,
            preMealBg = null,
            actualInsulinDoseIU = 8.0f,
            feedbackStatus = PostMealFeedbackStatus.STABLE,
            actualPostMealBg = null,
        )

        assertTrue("carbRatioFactor should drop toward observed 60/8/12=0.625", res.newCarbRatioFactor < 1.0f)
        assertTrue("kUser should rise proportionally", res.newKUser > 1.0f)
        assertTrue("Effective ICR must move below 12.0", res.effectiveIcr < 12.0f)
    }

    @Test
    fun calibrateFromFeedback_lowFeedbackRelaxesIcrAndLowersKUser() {
        val res = engine.calibrateFromFeedback(
            currentKUser = 1.2f,
            currentCarbRatioFactor = 1.0f,
            totalCarbIntake = 50f,
            predictedPeakDeltaG = 2.0f,
            actualInsulinDoseIU = 4.0f,
            feedbackStatus = PostMealFeedbackStatus.LOW,
        )
        assertTrue("Hypo feedback must decrease kUser", res.newKUser < 1.2f)
        assertTrue("Hypo feedback must raise carbRatioFactor to lower reference IU", res.newCarbRatioFactor > 1.0f)
    }

    @Test
    fun calibrateFromFeedback_optionalMeasuredBgRefinesEmaWithinClamp() {
        val res = engine.calibrateFromFeedback(
            currentKUser = 1.0f,
            currentCarbRatioFactor = 1.0f,
            totalCarbIntake = 60f,
            predictedPeakDeltaG = 2.0f,
            preMealBg = 5.5f,
            actualInsulinDoseIU = 5.0f,
            feedbackStatus = PostMealFeedbackStatus.HIGH,
            actualPostMealBg = 11.5f, // deltaActual = 6.0 >> pred 2.0, clamped to 1.18 max step
        )
        // EMA: (0.72 * 1.0) + (0.28 * 1.18) = 1.0504f or check delta within 0.05
        assertTrue(res.newKUser > 1.0f && res.newKUser <= 1.10f)
        assertTrue("Hyperglycemia should tighten carbRatioFactor", res.newCarbRatioFactor < 1.0f)
    }

    @Test
    fun calibrateFromFeedback_overdoseLow_doesNotFalselyDropKUser_andStressNormalizes() {
        // User takes 12 IU vs resting reference 5.0 IU (overdose) -> LOW feedback should relax ICR
        // WITHOUT crushing resting glycemic response kUser.
        val overdoseLow = engine.calibrateFromFeedback(
            currentKUser = 1.0f,
            currentCarbRatioFactor = 1.0f,
            totalCarbIntake = 60f,
            predictedPeakDeltaG = 2.0f,
            actualInsulinDoseIU = 12f,
            feedbackStatus = PostMealFeedbackStatus.LOW,
        )
        assertEquals(1.0f, overdoseLow.newKUser, 0.001f)
        assertTrue("Overdose hypo must raise carbRatioFactor to lower reference dose", overdoseLow.newCarbRatioFactor > 1.0f)

        // With 1.25x stress factor, 5.5 IU under stress equates to 4.4 IU resting -> lower resting kUser than unadjusted 5.5 IU
        val restingStable = engine.calibrateFromFeedback(
            currentKUser = 1.0f,
            currentCarbRatioFactor = 1.0f,
            totalCarbIntake = 60f,
            predictedPeakDeltaG = 2.0f,
            actualInsulinDoseIU = 5.5f,
            feedbackStatus = PostMealFeedbackStatus.STABLE,
            stressFactor = 1.0f,
        )
        val stressedStable = engine.calibrateFromFeedback(
            currentKUser = 1.0f,
            currentCarbRatioFactor = 1.0f,
            totalCarbIntake = 60f,
            predictedPeakDeltaG = 2.0f,
            actualInsulinDoseIU = 5.5f,
            feedbackStatus = PostMealFeedbackStatus.STABLE,
            stressFactor = 1.25f,
        )
        assertTrue("Stress factor must dampen resting kUser inflation", stressedStable.newKUser < restingStable.newKUser)
    }

    @Test
    fun boundingBox_normalizesBothUnitAnd1000Scales() {
        val vlm1000 = BoundingBox.fromList(listOf(100f, 200f, 600f, 800f))!!
        assertEquals(0.1f, vlm1000.ymin, 0.001f)
        assertEquals(0.2f, vlm1000.xmin, 0.001f)
        assertEquals(0.6f, vlm1000.ymax, 0.001f)
        assertEquals(0.8f, vlm1000.xmax, 0.001f)
        assertTrue(vlm1000.isValidArea())

        val tinyBox = BoundingBox.fromList(listOf(0.1f, 0.1f, 0.12f, 0.12f))!!
        assertFalse(tinyBox.isValidArea())
    }

    @Test
    fun insulinBand_scalesDynamicallyWithPhysiologicalStressFactor() {
        val neutralBand = insulinBandCalculator.calculate(
            insulinType = InsulinType.RAPID,
            totalCarbIntake = 60f,
            carbRatioFactor = 1.0f,
            stressFactor = 1.0f,
        )
        val illnessBand = insulinBandCalculator.calculate(
            insulinType = InsulinType.RAPID,
            totalCarbIntake = 60f,
            carbRatioFactor = 1.0f,
            stressFactor = PhysiologicalStressTag.ILLNESS.internalFactor, // 1.25x resistance
        )
        val exerciseBand = insulinBandCalculator.calculate(
            insulinType = InsulinType.RAPID,
            totalCarbIntake = 60f,
            carbRatioFactor = 1.0f,
            stressFactor = PhysiologicalStressTag.EXERCISE.internalFactor, // 0.80x higher sensitivity
        )

        assertTrue("Illness stress must raise reference IU baseline", illnessBand.baseIU > neutralBand.baseIU)
        assertTrue("Illness stress must tighten effective ICR", illnessBand.effectiveCarbRatio < neutralBand.effectiveCarbRatio)
        assertTrue("Post-exercise must reduce reference IU baseline", exerciseBand.baseIU < neutralBand.baseIU)
        assertTrue("Post-exercise must relax effective ICR", exerciseBand.effectiveCarbRatio > neutralBand.effectiveCarbRatio)
        assertEquals(neutralBand.baseIU * 1.25f, illnessBand.baseIU, 0.01f)
        assertEquals(neutralBand.baseIU * 0.80f, exerciseBand.baseIU, 0.01f)
    }
}
