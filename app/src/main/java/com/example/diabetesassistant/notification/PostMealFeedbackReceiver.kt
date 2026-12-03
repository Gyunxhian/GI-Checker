package com.example.diabetesassistant.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.example.diabetesassistant.camera.AnalysisResultJson
import com.example.diabetesassistant.data.local.preferences.UserPreferencesDataSource
import com.example.diabetesassistant.data.repository.FoodRecordRepository
import com.example.diabetesassistant.data.repository.UserRepository
import com.example.diabetesassistant.domain.algorithm.GlucosePredictionEngine
import com.example.diabetesassistant.domain.algorithm.PhysiologicalStressTag
import com.example.diabetesassistant.domain.algorithm.PostMealFeedbackStatus
import com.google.gson.Gson
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 接收通知栏快捷按钮点击（偏低 / 平稳 / 偏高），
 * 即刻联合当餐实际注射剂量与摄入碳水反向校准用户敏感度 k_user 及胰岛素参考区间。
 */
class PostMealFeedbackReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ReceiverEntryPoint {
        fun foodRecordRepository(): FoodRecordRepository
        fun userRepository(): UserRepository
        fun userPreferencesDataSource(): UserPreferencesDataSource
        fun glucosePredictionEngine(): GlucosePredictionEngine
    }

    override fun onReceive(context: Context, intent: Intent) {
        val recordId = intent.getLongExtra(PostMealNotificationHelper.EXTRA_RECORD_ID, -1L)
        if (recordId <= 0L) return

        val feedbackStatus = when (intent.action) {
            PostMealNotificationHelper.ACTION_FEEDBACK_LOW -> PostMealFeedbackStatus.LOW
            PostMealNotificationHelper.ACTION_FEEDBACK_STABLE -> PostMealFeedbackStatus.STABLE
            PostMealNotificationHelper.ACTION_FEEDBACK_HIGH -> PostMealFeedbackStatus.HIGH
            else -> return
        }

        PostMealNotificationHelper.cancelNotification(context, recordId)

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    ReceiverEntryPoint::class.java,
                )
                val foodRepo = entryPoint.foodRecordRepository()
                val userRepo = entryPoint.userRepository()
                val prefs = entryPoint.userPreferencesDataSource()
                val engine = entryPoint.glucosePredictionEngine()

                val record = foodRepo.getById(recordId) ?: return@launch
                val gson = Gson()
                val parsed = try {
                    gson.fromJson(record.aiJson, AnalysisResultJson::class.java)
                } catch (_: Exception) {
                    null
                } ?: return@launch

                val userId = prefs.signedInUserIdFlow.first() ?: 1L
                val profile = userRepo.getHealthProfile(userId) ?: return@launch

                val peakDelta = parsed.curvePoints?.maxOfOrNull { it.deltaG }
                    ?: parsed.curvePoints?.maxOfOrNull { it.bloodSugar - parsed.bloodSugarStart }
                    ?: 2.0f

                val baseK = parsed.calibrationBaseKUser ?: profile.kUser
                val baseFactor = parsed.calibrationBaseCarbRatioFactor ?: profile.carbRatioFactor
                val baseCount = parsed.calibrationBaseCount ?: profile.calibrationCount
                val stressTags = parsed.stressTags
                    ?.mapNotNull { name -> PhysiologicalStressTag.entries.firstOrNull { it.name == name } }
                    ?.toSet()
                    ?: emptySet()
                val stressFactor = PhysiologicalStressTag.combinedFactor(stressTags)

                val calibration = engine.calibrateFromFeedback(
                    currentKUser = baseK,
                    currentCarbRatioFactor = baseFactor,
                    totalCarbIntake = parsed.totalCarbIntake,
                    predictedPeakDeltaG = peakDelta,
                    preMealBg = parsed.preMealBgOptional,
                    actualInsulinDoseIU = parsed.actualInsulinDoseIU,
                    feedbackStatus = feedbackStatus,
                    actualPostMealBg = null,
                    stressFactor = stressFactor,
                )

                userRepo.saveHealthProfile(
                    profile.copy(
                        kUser = calibration.newKUser,
                        carbRatioFactor = calibration.newCarbRatioFactor,
                        calibrationCount = baseCount + 1,
                    )
                )

                val updatedJson = gson.toJson(
                    parsed.copy(
                        postMealFeedbackStatus = feedbackStatus.name,
                        calibrationBaseKUser = baseK,
                        calibrationBaseCarbRatioFactor = baseFactor,
                        calibrationBaseCount = baseCount,
                    )
                )
                foodRepo.update(record.copy(aiJson = updatedJson))

                CoroutineScope(Dispatchers.Main).launch {
                    Toast.makeText(
                        context.applicationContext,
                        "${feedbackStatus.label} · ${calibration.summaryText}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
