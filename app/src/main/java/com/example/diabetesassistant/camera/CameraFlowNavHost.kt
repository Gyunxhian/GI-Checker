package com.example.diabetesassistant.camera

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.diabetesassistant.ui.components.BoidsLoadingOverlay
import kotlinx.coroutines.launch

@Composable
fun CameraFlowNavHost(
    viewModel: CameraRecognitionViewModel,
    onExitCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nestedNavController = rememberNavController()
    val nestedBackStackEntry by nestedNavController.currentBackStackEntryAsState()
    val currentRoute = nestedBackStackEntry?.destination?.route
    val state by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var waitingForAnalysisResult by remember { mutableStateOf(false) }

    LaunchedEffect(waitingForAnalysisResult, state.isLoading, state.error, state.savedFoodRecordId) {
        if (waitingForAnalysisResult && !state.isLoading && state.error == null && state.savedFoodRecordId != null) {
            waitingForAnalysisResult = false
            nestedNavController.navigate(CameraRoute.Detail) {
                popUpTo(CameraRoute.Capture) { inclusive = true }
            }
        }
    }

    BackHandler {
        if (state.isLoading || state.error != null) {
            waitingForAnalysisResult = false
            viewModel.dismissAnalysisOverlay()
        } else if (currentRoute == CameraRoute.Capture) {
            onExitCamera()
        } else {
            nestedNavController.popBackStack()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = nestedNavController,
            startDestination = CameraRoute.Capture,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                fadeIn(animationSpec = tween(320, easing = LinearOutSlowInEasing)) +
                    slideInHorizontally(animationSpec = tween(320, easing = LinearOutSlowInEasing)) { fullWidth -> fullWidth / 18 }
            },
            exitTransition = {
                fadeOut(animationSpec = tween(240)) +
                    slideOutHorizontally(animationSpec = tween(240)) { -(it / 22) }
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(240)) +
                    slideInHorizontally(animationSpec = tween(240)) { -(it / 22) }
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(320)) +
                    slideOutHorizontally(animationSpec = tween(320)) { fullWidth -> fullWidth / 18 }
            },
        ) {
            composable(CameraRoute.Capture) {
                CameraCaptureScreen(
                    viewModel = viewModel,
                    onExitCamera = onExitCamera,
                    onNavigateToLoading = {
                        waitingForAnalysisResult = true
                        scope.launch {
                            viewModel.startAnalysis()
                        }
                    },
                )
            }
            composable(CameraRoute.Detail) {
                ArchiveDetailScreen(
                    uiState = state,
                    onStapleIntakeChange = { viewModel.updateStapleIntake(it) },
                    onVegIntakeChange = { viewModel.updateVegIntake(it) },
                    onMeatIntakeChange = { viewModel.updateMeatIntake(it) },
                    onBloodSugarChange = { viewModel.updateBloodSugarStart(it) },
                    onInsulinTypeChange = { viewModel.updateInsulinType(it) },
                    onManualStapleCarbsChange = { viewModel.updateManualStapleCarbs(it) },
                    onToggleStressTag = { viewModel.toggleStressTag(it) },
                    onPreMealBgOptionalChange = { viewModel.updatePreMealBgOptional(it) },
                    onActualInsulinDoseChange = { viewModel.updateActualInsulinDose(it) },
                    onInsulinTimingChange = { viewModel.updateInsulinTiming(it) },
                    onSubmitPostMealFeedback = { status, bg -> viewModel.submitPostMealFeedback(status, bg) },
                    onSave = {
                        viewModel.saveOrUpdateRecord {
                            viewModel.resetFlow()
                            onExitCamera()
                        }
                    },
                    onBack = {
                        viewModel.resetFlow()
                        onExitCamera()
                    },
                )
            }
        }

        // 原地变暗悬浮 Overlay 加载，无需独立 Loading 页面
        BoidsLoadingOverlay(
            visible = state.isLoading || (waitingForAnalysisResult && state.error != null),
            stage = state.analysisStage,
            error = state.error,
            onRetry = {
                waitingForAnalysisResult = true
                scope.launch { viewModel.startAnalysis() }
            },
            onCancel = {
                waitingForAnalysisResult = false
                viewModel.dismissAnalysisOverlay()
            },
        )
    }
}
