package com.example.diabetesassistant.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.diabetesassistant.camera.AnalysisResultJson
import com.example.diabetesassistant.data.repository.FoodRecordRepository
import com.example.diabetesassistant.domain.algorithm.PostMealFeedbackStatus
import com.google.gson.Gson
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * 餐后 4~6 小时后台检查 Worker：
 * 若该餐食尚未在 App 内完成回访确认，则发送温和本地通知询问 低/稳/高 状态。
 */
class PostMealCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun foodRecordRepository(): FoodRecordRepository
    }

    override suspend fun doWork(): Result {
        val recordId = inputData.getLong(PostMealNotificationHelper.KEY_RECORD_ID, -1L)
        if (recordId <= 0L) return Result.success()

        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            WorkerEntryPoint::class.java,
        )
        val record = entryPoint.foodRecordRepository().getById(recordId) ?: return Result.success()
        val parsed = try {
            Gson().fromJson(record.aiJson, AnalysisResultJson::class.java)
        } catch (_: Exception) {
            null
        }
        val currentFeedback = PostMealFeedbackStatus.from(parsed?.postMealFeedbackStatus)
        if (currentFeedback != PostMealFeedbackStatus.PENDING) {
            return Result.success()
        }

        val dishName = inputData.getString(PostMealNotificationHelper.KEY_DISH_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: record.dishName.ifBlank { "上一餐" }

        PostMealNotificationHelper.showPostMealFeedbackNotification(
            context = applicationContext,
            recordId = recordId,
            dishName = dishName,
        )
        return Result.success()
    }
}
