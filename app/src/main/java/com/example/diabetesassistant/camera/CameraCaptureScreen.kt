package com.example.diabetesassistant.camera

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import com.example.diabetesassistant.R
import com.example.diabetesassistant.ui.components.AmbientGlowBackground
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.example.diabetesassistant.ui.theme.tabular
import java.io.File

internal fun copyPickedImageToCache(context: android.content.Context, source: Uri): Uri {
    val dir = File(context.filesDir, "meal_images").apply { mkdirs() }
    val outFile = File(dir, "picked_${System.currentTimeMillis()}_${(100..999).random()}.jpg")
    context.contentResolver.openInputStream(source)?.use { input ->
        outFile.outputStream().use { output -> input.copyTo(output) }
    } ?: error("无法打开相册图片")
    return Uri.fromFile(outFile)
}

private fun createCameraTempUri(context: android.content.Context): Uri {
    val dir = File(context.filesDir, "meal_images").apply { mkdirs() }
    val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
    if (!file.exists()) {
        file.createNewFile()
    }
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
}

/**
 * 现代极简餐盘多图暂存台
 * 直接调用手机自带系统相机与相册多选，无多余冗杂扫描框。
 */
@Composable
fun CameraCaptureScreen(
    viewModel: CameraRecognitionViewModel,
    onExitCamera: () -> Unit,
    onNavigateToLoading: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val stagedImages = uiState.stagedImages

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    // 1. 系统自带原生相机调用
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success) {
            pendingCameraUri?.let { uri ->
                viewModel.addStagedImage(uri.toString())
            }
        }
    }

    // 2. 系统相册多图选取
    val pickMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val copiedUris = uris.mapNotNull { uri ->
                try {
                    copyPickedImageToCache(context, uri).toString()
                } catch (e: Exception) {
                    null
                }
            }
            viewModel.addStagedImages(copiedUris)
        }
    }

    fun launchNativeCamera() {
        if (stagedImages.size >= 6) {
            Toast.makeText(context, "一次最多添加 6 张餐盘照片", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = createCameraTempUri(context)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    fun launchGallery() {
        if (stagedImages.size >= 6) {
            Toast.makeText(context, "一次最多添加 6 张餐盘照片", Toast.LENGTH_SHORT).show()
            return
        }
        pickMultipleLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val brandGreen = HealthPalette.brandGreen()
    val cardBg = HealthPalette.cardBackground()
    val textPrimary = HealthPalette.textPrimary()
    val textMuted = HealthPalette.textMuted()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = HealthPalette.canvasBackground(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部导航栏，适配状态栏安全区域（去生硬灰边框，改用柔焦玻璃底）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBg.copy(alpha = 0.92f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onExitCamera) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_arrow_left),
                            contentDescription = "返回",
                            tint = textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "记录本次餐盘",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = textPrimary,
                        )
                        Text(
                            text = "支持拍摄或上传多道菜品，一次性合并测算",
                            style = MaterialTheme.typography.labelSmall,
                            color = textMuted,
                        )
                    }
                    if (stagedImages.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearStagedImages() }) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_trash),
                                contentDescription = "清空全部",
                                tint = HealthPalette.Danger,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // 主展示区
            if (stagedImages.isEmpty()) {
                val pulseTrans = rememberInfiniteTransition(label = "viewfinderPulse")
                val pulseScale by pulseTrans.animateFloat(
                    initialValue = 0.97f,
                    targetValue = 1.03f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2400, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "pulseScale",
                )

                // 空态：3D 磨砂玻璃营养镜头主视觉插画 + 柔和反光景框
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(216.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = size.minDimension * 0.50f * pulseScale
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            brandGreen.copy(alpha = 0.24f),
                                            brandGreen.copy(alpha = 0.06f),
                                            Color.Transparent,
                                        ),
                                        center = center,
                                        radius = r,
                                    ),
                                    center = center,
                                    radius = r,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(184.dp)
                                    .shadow(
                                        elevation = 16.dp,
                                        shape = RoundedCornerShape(32.dp),
                                        ambientColor = brandGreen.copy(alpha = 0.28f),
                                        spotColor = brandGreen.copy(alpha = 0.34f),
                                    )
                                    .clip(RoundedCornerShape(32.dp))
                                    .border(
                                        width = 1.dp,
                                        brush = Brush.linearGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.58f),
                                                brandGreen.copy(alpha = 0.25f),
                                                Color.Transparent,
                                            )
                                        ),
                                        shape = RoundedCornerShape(32.dp),
                                    ),
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.illu_capture_hero),
                                    contentDescription = "餐盘营养识别视窗",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "拍摄这一餐的全部菜品与主食",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = textPrimary,
                            )
                            Text(
                                text = "支持一次拍摄多张照片（例如主菜、米饭、汤碗）。\n两阶段视觉精算将合并全部菜品并推演餐后 ΔG。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = textMuted,
                                textAlign = TextAlign.Center,
                                lineHeight = 22.sp,
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        Button(
                            onClick = { launchNativeCamera() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = brandGreen,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(painterResource(LucideR.drawable.lucide_ic_camera), contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("调用系统相机拍照", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }

                        Button(
                            onClick = { launchGallery() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HealthPalette.chipSurface(),
                                contentColor = textPrimary,
                            ),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        ) {
                            Icon(painterResource(LucideR.drawable.lucide_ic_image), contentDescription = null, tint = brandGreen, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("从手机相册多选", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                // 已有照片暂存网格
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "已添加照片 (${stagedImages.size}/6)",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = textPrimary,
                        )
                        Text(
                            text = "轻点右上角 × 可移除单张",
                            style = MaterialTheme.typography.labelSmall,
                            color = textMuted,
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        itemsIndexed(stagedImages) { index, uriString ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp),
                                colors = CardDefaults.cardColors(containerColor = cardBg),
                                border = androidx.compose.foundation.BorderStroke(1.dp, HealthPalette.cardBorder()),
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = uriString,
                                        contentDescription = "已选菜品 $index",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )

                                    // 菜品序号胶囊
                                    Surface(
                                        shape = RoundedCornerShape(bottomEnd = 10.dp),
                                        color = brandGreen.copy(alpha = 0.88f),
                                        modifier = Modifier.align(Alignment.TopStart),
                                    ) {
                                        Text(
                                            text = "餐盘 ${index + 1}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }

                                    // 单张删除按钮
                                    Surface(
                                        onClick = { viewModel.removeStagedImage(uriString) },
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.65f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(28.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(LucideR.drawable.lucide_ic_x),
                                                contentDescription = "移除此图",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 如果未满 6 张，显示添加更多按钮卡片
                        if (stagedImages.size < 6) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = cardBg),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.2.dp,
                                        brandGreen.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            IconButton(
                                                onClick = { launchNativeCamera() },
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .background(HealthPalette.pastelMint(), CircleShape),
                                            ) {
                                                Icon(
                                                    painterResource(LucideR.drawable.lucide_ic_camera),
                                                    contentDescription = "继续拍照",
                                                    tint = brandGreen,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { launchGallery() },
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .background(HealthPalette.pastelMint(), CircleShape),
                                            ) {
                                                Icon(
                                                    painterResource(LucideR.drawable.lucide_ic_image_plus),
                                                    contentDescription = "相册加图",
                                                    tint = brandGreen,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "追加餐盘照片",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = textPrimary,
                                        )
                                        Text(
                                            text = "拍照或相册选图",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = textMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 底部启动分析栏，适配导航栏安全区域
            if (stagedImages.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = cardBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, HealthPalette.cardBorder()),
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onNavigateToLoading,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = brandGreen,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(painterResource(LucideR.drawable.lucide_ic_sparkles), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "开始智能分析餐盘 (${stagedImages.size} 张)",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}
