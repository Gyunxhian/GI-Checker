package com.example.diabetesassistant.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * GI-Checker 临床极简 × 植物森绿 Design Tokens
 * 融合 Apple Health / Levels / Ultrahuman 现代代谢面板规范与本品牌森绿调性。
 */
object HealthPalette {
    // ─── 核心品牌森绿色阶 ───────────────────────────────────────────
    val Accent = Color(0xFF34D399)
    val LightBackground = Color(0xFFE6F3EC)
    val Primary = Color(0xFF1B6B46)
    val Secondary = Color(0xFF2D8A5E)
    val Dark = Color(0xFF145335)
    val Darkest = Color(0xFF0E3B26)

    // ─── 辅助语义色（严格保留给曲线、阈值与分类） ─────────────────
    val Danger = Color(0xFFDC2626)
    val Warning = Color(0xFFD97706)
    val LowGlucose = Color(0xFF2563EB)

    // ─── 胰岛素参考色带三色 ───────────────────────────────────────
    val InsulinLow = Color(0xFF3B82F6)
    val InsulinMid = Color(0xFF22C55E)
    val InsulinHigh = Color(0xFFEF4444)

    // ─── 玻璃拟态通用 ─────────────────────────────────────────────
    val GlassWhite = Color(0xCCFFFFFF)
    val GlassBorder = Color(0xFFE8ECEF)

    // ─── 现代临床极简基底色 ───────────────────────────────────────
    val SurfaceCanvas = Color(0xFFF8F9FA)
    val AuraMint = Color(0xFF1F6E4A)
    val AuraLavender = Color(0xFF6366F1)
    val AuraPeach = Color(0xFFF59E0B)

    val PastelPeach = Color(0xFFFEF2F2)
    val PastelLavender = Color(0xFFEEF2FF)
    val PastelButter = Color(0xFFFFFBEB)
    val PastelMint = Color(0xFFECFDF5)
    val PastelBlue = Color(0xFFEFF6FF)

    val DeepPetrol = Color(0xFF0F4C5C)
    val FrostedBorder = Color(0xFFE8ECEF)
    val FrostedTint = Color(0xCCFFFFFF)

    // ─── 三分类语义色彩 (STAPLE / PROTEIN / VEGETABLE) ───────────
    @Composable
    fun stapleText(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

    @Composable
    fun stapleBg(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF2C2111) else Color(0xFFFEF3C7)

    @Composable
    fun stapleBorder(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF78350F) else Color(0xFFFCD34D)

    @Composable
    fun proteinText(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFFA5B4FC) else Color(0xFF3730A3)

    @Composable
    fun proteinBg(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF1B1F36) else Color(0xFFE0E7FF)

    @Composable
    fun proteinBorder(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF3730A3) else Color(0xFFA5B4FC)

    @Composable
    fun vegetableText(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF6EE7B7) else Color(0xFF15803D)

    @Composable
    fun vegetableBg(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF10281C) else Color(0xFFDCFCE7)

    @Composable
    fun vegetableBorder(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF166534) else Color(0xFF86EFAC)

    // ─── 动态深浅色响应式语义色彩 ──────────────────────────────────
    @Composable
    fun brandGreen(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF34D399) else Color(0xFF1B6B46)

    @Composable
    fun textPrimary(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFFF8FAFC) else Color(0xFF111827)

    @Composable
    fun textSecondary(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)

    @Composable
    fun textMuted(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8)

    @Composable
    fun canvasBackground(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF0B0C0F) else Color(0xFFF3F5F7)

    @Composable
    fun cardBackground(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF16181D) else Color(0xFFFFFFFF)

    @Composable
    fun cardBorder(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF23272E) else Color(0xFFE3E9E6)

    @Composable
    fun frostedOverlay(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xD916191E) else Color(0xE6FFFFFF)

    @Composable
    fun chipSurface(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF23262E) else Color(0xFFECEFF3)

    @Composable
    fun chipBorder(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF2E333C) else Color(0xFFDCE4E0)

    @Composable
    fun pastelMint(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF122B20) else Color(0xFFECFDF5)

    @Composable
    fun pastelLavender(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF1E2038) else Color(0xFFEEF2FF)

    @Composable
    fun pastelButter(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF292112) else Color(0xFFFFFBEB)

    @Composable
    fun pastelBlue(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF15243A) else Color(0xFFEFF6FF)

    @Composable
    fun pastelPeach(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF2D191B) else Color(0xFFFEF2F2)

    @Composable
    fun auraMint(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF1B6B46).copy(alpha = 0.24f) else Color(0xFF1B6B46).copy(alpha = 0.08f)

    @Composable
    fun auraLavender(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF10B981).copy(alpha = 0.12f) else Color(0xFF2D8A5E).copy(alpha = 0.05f)

    @Composable
    fun auraPeach(isDark: Boolean = LocalIsDarkTheme.current): Color =
        if (isDark) Color(0xFF064E3B).copy(alpha = 0.16f) else Color(0xFF34D399).copy(alpha = 0.06f)
}
