package com.example.diabetesassistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.diabetesassistant.camera.CameraRecognitionViewModel
import com.example.diabetesassistant.camera.copyPickedImageToCache
import com.example.diabetesassistant.navigation.AppNavHost
import com.example.diabetesassistant.navigation.ArchiveSecondaryRoute
import com.example.diabetesassistant.navigation.MainDestination
import com.example.diabetesassistant.ui.components.BoidsLoadingOverlay
import com.example.diabetesassistant.ui.components.GooeyFloatingMenu
import com.example.diabetesassistant.ui.screens.AppStateViewModel
import com.example.diabetesassistant.ui.screens.AuthOnboardingMode
import com.example.diabetesassistant.ui.screens.AuthOnboardingScreen
import com.example.diabetesassistant.ui.theme.DiabetesAssistantTheme
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.example.diabetesassistant.ui.theme.LocalIsDarkTheme
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

@Composable
fun DiabetesAssistantApp(
    appStateViewModel: AppStateViewModel = hiltViewModel(),
    pendingNotificationRecordId: Long? = null,
    onConsumeNotificationRecordId: () -> Unit = {},
) {
    val onboardingCompleted by appStateViewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val authState by appStateViewModel.authFormState.collectAsStateWithLifecycle()
    val onboardingSubmissionState by appStateViewModel.onboardingSubmissionState.collectAsStateWithLifecycle()
    val guardianDays by appStateViewModel.guardianDays.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        appStateViewModel.ensureSingleUserSignedIn()
    }

    if (!onboardingCompleted) {
        AuthOnboardingScreen(
            mode = AuthOnboardingMode.OnboardingOnly,
            authState = authState,
            onboardingSubmissionState = onboardingSubmissionState,
            onAuthModeChange = appStateViewModel::setRegisterMode,
            onNicknameChange = appStateViewModel::updateNickname,
            onAccountChange = appStateViewModel::updateAccount,
            onPasswordChange = appStateViewModel::updatePassword,
            onAuthSubmit = appStateViewModel::submitAuth,
            onCompleteOnboarding = appStateViewModel::completeOnboarding,
        )
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val currentDestination = MainDestination.fromRoute(currentRoute)
    val mainTabRoutes = remember {
        listOf(MainDestination.Home.route, MainDestination.Archive.route, MainDestination.Life.route)
    }
    val showBottomControls = mainTabRoutes.contains(currentRoute)

    // 通知权限礼貌申请（Android 13+，用于餐后 4~6 小时校准通知）
    var notificationPrompted by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    LaunchedEffect(onboardingCompleted) {
        if (onboardingCompleted && !notificationPrompted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPrompted = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // 通知点击直达餐盘复盘详情页
    LaunchedEffect(pendingNotificationRecordId) {
        val targetId = pendingNotificationRecordId
        if (targetId != null && targetId > 0L) {
            navController.navigate(ArchiveSecondaryRoute.mealDetail(targetId)) {
                launchSingleTop = true
            }
            onConsumeNotificationRecordId()
        }
    }

    // 唯一识别入口直发相册多图分析状态
    val galleryAnalysisViewModel: CameraRecognitionViewModel = hiltViewModel()
    val galleryState by galleryAnalysisViewModel.uiState.collectAsStateWithLifecycle()
    var waitingForGalleryResult by remember { mutableStateOf(false) }
    var gooeyExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(
        waitingForGalleryResult,
        galleryState.isLoading,
        galleryState.error,
        galleryState.savedFoodRecordId,
    ) {
        val savedId = galleryState.savedFoodRecordId
        if (waitingForGalleryResult && !galleryState.isLoading && galleryState.error == null && savedId != null) {
            waitingForGalleryResult = false
            galleryAnalysisViewModel.resetFlow()
            navController.navigate(ArchiveSecondaryRoute.mealDetail(savedId)) {
                launchSingleTop = true
            }
        }
    }

    val pickGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val copied = uris.mapNotNull { uri ->
                runCatching { copyPickedImageToCache(context, uri).toString() }.getOrNull()
            }
            if (copied.isNotEmpty()) {
                galleryAnalysisViewModel.resetFlow()
                galleryAnalysisViewModel.addStagedImages(copied)
                waitingForGalleryResult = true
                scope.launch {
                    galleryAnalysisViewModel.startAnalysis()
                }
            }
        }
    }

    val hazeState = rememberHazeState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HealthPalette.canvasBackground()),
    ) {
        AppNavHost(
            navController = navController,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
            guardianDays = guardianDays,
        )

        if (showBottomControls) {
            // 左下角紧凑 Haze 毛玻璃导航胶囊（为右下角 Gooey 球预留 88dp 净空）
            LeftFrostedNavigationCapsule(
                currentDestination = currentDestination,
                navController = navController,
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, end = 88.dp, bottom = 12.dp),
            )

            // 右下角唯一识别入口：纯图标 Gooey 液态气泡菜单
            GooeyFloatingMenu(
                expanded = gooeyExpanded,
                onToggleExpand = { gooeyExpanded = !gooeyExpanded },
                onDismiss = { gooeyExpanded = false },
                onCameraClick = {
                    gooeyExpanded = false
                    navController.navigate(MainDestination.Camera.route) {
                        launchSingleTop = true
                    }
                },
                onGalleryClick = {
                    gooeyExpanded = false
                    pickGalleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars),
            )
        }

        // 相册多选直达识别：原地变暗 Boids 鱼群 Overlay
        BoidsLoadingOverlay(
            visible = galleryState.isLoading || (waitingForGalleryResult && galleryState.error != null),
            stage = galleryState.analysisStage,
            error = galleryState.error,
            onRetry = {
                waitingForGalleryResult = true
                scope.launch { galleryAnalysisViewModel.startAnalysis() }
            },
            onCancel = {
                waitingForGalleryResult = false
                galleryAnalysisViewModel.dismissAnalysisOverlay()
                galleryAnalysisViewModel.resetFlow()
            },
        )
    }
}

@Composable
private fun LeftFrostedNavigationCapsule(
    currentDestination: MainDestination,
    navController: NavHostController,
    hazeState: dev.chrisbanes.haze.HazeState,
    modifier: Modifier = Modifier,
) {
    val regularDestinations = listOf(
        MainDestination.Home,
        MainDestination.Archive,
        MainDestination.Life,
    )

    fun navigate(destination: MainDestination) {
        if (currentDestination == destination) return
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = destination != MainDestination.Home
            }
            launchSingleTop = true
            restoreState = destination != MainDestination.Home
        }
    }

    val springSpecFloat = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val frostedDockColor = Color(0xFF161C1A)
    val specularDockRim = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (LocalIsDarkTheme.current) 0.24f else 0.48f),
            Color(0xFF34D399).copy(alpha = 0.16f),
            Color.Transparent,
        )
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(31.dp),
                ambientColor = Color(0xFF0A1F16).copy(alpha = 0.34f),
                spotColor = Color(0xFF0A1F16).copy(alpha = 0.38f),
                clip = false,
            )
            .clip(RoundedCornerShape(31.dp))
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = frostedDockColor.copy(alpha = 0.88f),
                    tint = HazeTint(frostedDockColor.copy(alpha = 0.84f)),
                    blurRadius = 24.dp,
                ),
            )
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent,
                        Color(0xFF1B6B46).copy(alpha = 0.12f),
                    )
                )
            )
            .border(0.85.dp, specularDockRim, RoundedCornerShape(31.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        regularDestinations.forEach { destination ->
            val isSelected = currentDestination == destination
            val itemWeight by animateFloatAsState(
                targetValue = if (isSelected) 1.72f else 1.0f,
                animationSpec = springSpecFloat,
                label = "itemWeight_${destination.route}",
            )

            BottomNavPillItem(
                destination = destination,
                selected = isSelected,
                onClick = { navigate(destination) },
                modifier = Modifier.weight(itemWeight),
            )
        }
    }
}

@Composable
private fun BottomNavPillItem(
    destination: MainDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeAccent = Color(0xFF145337)
    val contentColor by animateColorAsState(
        targetValue = if (selected) activeAccent else Color(0xFFC8D3CE),
        animationSpec = tween(220),
        label = "pillContentColor",
    )
    val pillBgColor by animateColorAsState(
        targetValue = if (selected) Color(0xFFFAFDFB) else Color.Transparent,
        animationSpec = tween(220),
        label = "pillBgColor",
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .then(
                if (selected) {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = RoundedCornerShape(25.dp),
                        ambientColor = Color.White.copy(alpha = 0.30f),
                        spotColor = Color(0xFF1B6B46).copy(alpha = 0.25f),
                        clip = false,
                    )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(25.dp))
            .background(pillBgColor)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 0.75.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(Color.White, Color.White.copy(alpha = 0.35f), Color.Transparent)
                        ),
                        shape = RoundedCornerShape(25.dp),
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (selected) 10.dp else 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(destination.icon),
                contentDescription = stringResource(destination.titleRes),
                tint = contentColor,
                modifier = Modifier.size(19.dp),
            )
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(180)) + expandHorizontally(),
                exit = fadeOut(tween(120)) + shrinkHorizontally(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(destination.titleRes),
                        fontSize = 12.5.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DiabetesAssistantAppPreview() {
    DiabetesAssistantTheme {
        DiabetesAssistantApp()
    }
}
