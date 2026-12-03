package com.example.diabetesassistant.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.diabetesassistant.MainActivity
import com.example.diabetesassistant.R
import java.util.concurrent.TimeUnit

object PostMealNotificationHelper {
    const val CHANNEL_ID = "post_meal_check_channel"
    const val EXTRA_RECORD_ID = "extra_post_meal_record_id"
    const val EXTRA_FEEDBACK_ACTION = "extra_post_meal_feedback_action"

    const val ACTION_FEEDBACK_LOW = "com.example.diabetesassistant.ACTION_POST_MEAL_LOW"
    const val ACTION_FEEDBACK_STABLE = "com.example.diabetesassistant.ACTION_POST_MEAL_STABLE"
    const val ACTION_FEEDBACK_HIGH = "com.example.diabetesassistant.ACTION_POST_MEAL_HIGH"

    const val KEY_RECORD_ID = "key_record_id"
    const val KEY_DISH_NAME = "key_dish_name"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "餐后血糖回访与校准",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "餐后 4~6 小时轻柔询问血糖平稳情况，用于校准个人敏感度系数与参考区间"
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * 调度餐后 4~6 小时回访通知（默认延时 270 分钟 = 4.5 小时）。
     */
    fun schedulePostMealCheck(
        context: Context,
        recordId: Long,
        dishName: String,
        delayMinutes: Long = 270L,
    ) {
        if (recordId <= 0L) return
        val inputData = Data.Builder()
            .putLong(KEY_RECORD_ID, recordId)
            .putString(KEY_DISH_NAME, dishName.ifBlank { "上一餐" })
            .build()

        val request = OneTimeWorkRequestBuilder<PostMealCheckWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(inputData)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "post_meal_check_$recordId",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun showPostMealFeedbackNotification(
        context: Context,
        recordId: Long,
        dishName: String,
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_RECORD_ID, recordId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            recordId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun actionPendingIntent(action: String, codeOffset: Int): PendingIntent {
            val intent = Intent(context, PostMealFeedbackReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_RECORD_ID, recordId)
            }
            return PendingIntent.getBroadcast(
                context,
                recordId.toInt() * 10 + codeOffset,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        // 通知动作按钮严格按 低 / 稳 / 高 顺序排列
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("「$dishName」餐后约 5 小时回访")
            .setContentText("这餐后血糖是否有偏低或偏高？点一下即可更新个人参考基准")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "这餐「$dishName」已过餐后主要代谢窗口。请轻点下方状态（或点击进入选填实测血糖），系统将自动动态校准您的敏感度系数与胰岛素参考区间。"
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "偏低", actionPendingIntent(ACTION_FEEDBACK_LOW, 1))
            .addAction(0, "平稳", actionPendingIntent(ACTION_FEEDBACK_STABLE, 2))
            .addAction(0, "偏高", actionPendingIntent(ACTION_FEEDBACK_HIGH, 3))
            .build()

        NotificationManagerCompat.from(context).notify(notificationIdFor(recordId), notification)
    }

    fun cancelNotification(context: Context, recordId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(recordId))
    }

    private fun notificationIdFor(recordId: Long): Int = (recordId and 0x7FFFFFFF).toInt() + 1000
}
