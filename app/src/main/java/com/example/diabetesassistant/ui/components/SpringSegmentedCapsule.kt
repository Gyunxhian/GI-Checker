package com.example.diabetesassistant.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.diabetesassistant.ui.theme.HealthPalette
import com.example.diabetesassistant.ui.theme.LocalIsDarkTheme

/**
 * 临床极简带弹簧滑块动效的分段切换胶囊：
 * - 支持 2~4 个等宽分段，点击时滑块以阻尼弹簧平滑横向过渡；
 * - 采用同心圆角（外轨 11dp / 内块 8dp），避免大圆角空隙过宽；
 * - 深浅色均以高对比柔和森绿微光边框区分激活态，避免刺眼荧光块。
 */
@Composable
fun <T> SpringSegmentedCapsule(
    items: List<T>,
    selectedItem: T,
    labelSelector: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val isDark = LocalIsDarkTheme.current
    val brandGreen = HealthPalette.brandGreen()
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)

    val trackBg = HealthPalette.chipSurface()
    val thumbBg = if (isDark) Color(0xFF1A2B22) else Color.White

    BoxWithConstraints(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(trackBg)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / items.size
        val thumbOffsetX by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.70f,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "segmentedThumbOffset",
        )

        // 底部无边框平滑滑动指示块
        Box(
            modifier = Modifier
                .offset(x = thumbOffsetX)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(thumbBg),
        )

        // 顶层均分文字点击层
        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) brandGreen else HealthPalette.textSecondary(),
                    animationSpec = tween(durationMillis = 180),
                    label = "segmentedTextColor_$index",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(item) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelSelector(item),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                    )
                }
            }
        }
    }
}
