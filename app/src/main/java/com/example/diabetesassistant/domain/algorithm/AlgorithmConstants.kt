package com.example.diabetesassistant.domain.algorithm

/**
 * 核心算法常量（依据内分泌临床文献：UCSF/ADA ICR 1:3~1:36，Zeevi 2015 PPGR 个体变异性）。
 */
object AlgorithmConstants {
    /** 基础血糖换算系数。 */
    const val BLOOD_SUGAR_CONVERSION_K: Float = 0.05f

    /** 成人基础碳水系数（12g 碳水 / 1 IU 胰岛素）。 */
    const val CARB_RATIO: Float = 12f

    /** 高血糖阈值 (mmol/L)。 */
    const val HIGH_BLOOD_SUGAR_THRESHOLD: Float = 10.0f

    /** 偏高血糖阈值 (mmol/L)。 */
    const val ELEVATED_BLOOD_SUGAR_THRESHOLD: Float = 7.8f

    /** 低血糖阈值 (mmol/L)。 */
    const val LOW_BLOOD_SUGAR_THRESHOLD: Float = 3.9f

    /** 默认起始血糖 (mmol/L)。 */
    const val DEFAULT_BLOOD_SUGAR_START: Float = 5.0f

    /** 血糖曲线分钟数 (0~239 分钟)。 */
    const val BLOOD_SUGAR_POINT_COUNT: Int = 240

    /** 个人血糖敏感度系数 k_user 临床宽边界（覆盖高敏感蜜月期至重度胰岛素抵抗，约 11 倍跨度）。 */
    const val K_USER_MIN: Float = 0.30f
    const val K_USER_MAX: Float = 3.50f
    const val K_USER_DEFAULT: Float = 1.0f

    /** 胰岛素碳水比倍率边界（以 12g/IU 为基准，覆盖 1:3 至 1:36 临床谱系）。 */
    const val CARB_RATIO_FACTOR_MIN: Float = 0.25f
    const val CARB_RATIO_FACTOR_MAX: Float = 3.00f
    const val CARB_RATIO_FACTOR_DEFAULT: Float = 1.0f

    /** 闭环 EMA 学习率与单次安全截断比例。 */
    const val EMA_LEARNING_RATE: Float = 0.20f
    const val EMA_STEP_MIN_RATIO: Float = 0.82f
    const val EMA_STEP_MAX_RATIO: Float = 1.18f
}
