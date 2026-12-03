package com.example.diabetesassistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.diabetesassistant.notification.PostMealNotificationHelper
import com.example.diabetesassistant.ui.screens.AppStateViewModel
import com.example.diabetesassistant.ui.theme.DiabetesAssistantTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appStateViewModel: AppStateViewModel by viewModels()
    private var pendingRecordIdFromNotification by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractNotificationRecordId(intent)
        setContent {
            val themeMode by appStateViewModel.appThemeMode.collectAsStateWithLifecycle()
            DiabetesAssistantTheme(themeMode = themeMode) {
                DiabetesAssistantApp(
                    appStateViewModel = appStateViewModel,
                    pendingNotificationRecordId = pendingRecordIdFromNotification,
                    onConsumeNotificationRecordId = { pendingRecordIdFromNotification = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNotificationRecordId(intent)
    }

    private fun extractNotificationRecordId(intent: Intent?) {
        val id = intent?.getLongExtra(PostMealNotificationHelper.EXTRA_RECORD_ID, -1L) ?: -1L
        if (id > 0L) {
            pendingRecordIdFromNotification = id
        }
    }
}
