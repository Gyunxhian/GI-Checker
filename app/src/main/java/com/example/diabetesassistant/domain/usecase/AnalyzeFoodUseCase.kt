package com.example.diabetesassistant.domain.usecase

import android.util.Log
import com.example.diabetesassistant.camera.BitmapCropper
import com.example.diabetesassistant.data.local.BuiltInCarbFallback
import com.example.diabetesassistant.data.local.dao.CookingMethodDao
import com.example.diabetesassistant.data.model.Dish
import com.example.diabetesassistant.data.model.DishRecognitionResult
import com.example.diabetesassistant.data.model.FoodCategory
import com.example.diabetesassistant.data.model.Ingredient
import com.example.diabetesassistant.data.model.InsulinType
import com.example.diabetesassistant.data.remote.NetworkResult
import com.example.diabetesassistant.data.repository.AiRepository
import com.example.diabetesassistant.data.repository.NutritionRepository
import com.example.diabetesassistant.domain.algorithm.AlgorithmConstants
import com.example.diabetesassistant.domain.algorithm.BloodSugarPrediction
import com.example.diabetesassistant.domain.algorithm.BloodSugarPredictor
import com.example.diabetesassistant.domain.algorithm.CarbAndGiCalculator
import com.example.diabetesassistant.domain.algorithm.EstimateConfidence
import com.example.diabetesassistant.domain.algorithm.FocusPeriod
import com.example.diabetesassistant.domain.algorithm.FocusPeriodAnalyzer
import com.example.diabetesassistant.domain.algorithm.GlucosePredictionEngine
import com.example.diabetesassistant.domain.algorithm.InsulinBandCalculator
import com.example.diabetesassistant.domain.algorithm.InsulinBandResult
import com.example.diabetesassistant.domain.algorithm.PhysiologicalStressTag
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

private const val TAG = "Diabetes|AnalyzeFood"

/**
 * 两阶段视觉识别流程阶段标识（驱动散点鱼群 Overlay 动画切换状态）。
 */
enum class VisionAnalysisStage {
    STAGE_1_DETECT_AND_CROP,
    STAGE_2_ESTIMATE_AND_PREDICT,
}

/**
 * 餐食分析结果。
 */
data class AnalyzeFoodResult(
    val totalCarbIntake: Float,
    val stapleCarbsG: Float = 0f,
    val weightedGi: Float,
    val confidence: EstimateConfidence = EstimateConfidence.MEDIUM,
    val bloodSugarPrediction: BloodSugarPrediction,
    val insulinBand: InsulinBandResult,
    val focusPeriods: List<FocusPeriod>,
    val reminders: List<String>,
    val recognitionResult: DishRecognitionResult? = null,
    val ingredientCarbsMap: Map<String, Float> = emptyMap(),
)

/**
 * Step 0~7 全流程分析用例（支持两阶段 Detect-then-Estimate + 端侧裁切 + ΔG 引擎）。
 */
class AnalyzeFoodUseCase @Inject constructor(
    private val nutritionRepository: NutritionRepository,
    private val aiRepository: AiRepository,
    private val cookingMethodDao: CookingMethodDao,
    private val carbAndGiCalculator: CarbAndGiCalculator,
    private val bloodSugarPredictor: BloodSugarPredictor,
    private val insulinBandCalculator: InsulinBandCalculator,
    private val focusPeriodAnalyzer: FocusPeriodAnalyzer,
    private val glucosePredictionEngine: GlucosePredictionEngine = GlucosePredictionEngine(),
    private val bitmapCropper: BitmapCropper? = null,
) {
    private val gson = Gson()

    suspend operator fun invoke(
        imageUrl: String,
        stapleIntake: Float = 1.0f,
        vegIntake: Float = 1.0f,
        meatIntake: Float = 1.0f,
        insulinType: InsulinType,
        bloodSugarStart: Float = AlgorithmConstants.DEFAULT_BLOOD_SUGAR_START,
    ): NetworkResult<AnalyzeFoodResult> = invoke(
        imageUrls = listOf(imageUrl),
        stapleIntake = stapleIntake,
        vegIntake = vegIntake,
        meatIntake = meatIntake,
        insulinType = insulinType,
        bloodSugarStart = bloodSugarStart,
    )

    suspend operator fun invoke(
        imageUrl: String,
        meatRatio: Float,
        intakePercent: Float,
        insulinType: InsulinType,
        bloodSugarStart: Float = AlgorithmConstants.DEFAULT_BLOOD_SUGAR_START,
    ): NetworkResult<AnalyzeFoodResult> = invoke(
        imageUrls = listOf(imageUrl),
        meatRatio = meatRatio,
        intakePercent = intakePercent,
        insulinType = insulinType,
        bloodSugarStart = bloodSugarStart,
    )

    suspend operator fun invoke(
        imageUrls: List<String>,
        meatRatio: Float,
        intakePercent: Float,
        insulinType: InsulinType,
        bloodSugarStart: Float = AlgorithmConstants.DEFAULT_BLOOD_SUGAR_START,
    ): NetworkResult<AnalyzeFoodResult> {
        val s = intakePercent.coerceIn(0f, 1f)
        val v = ((2f * (1f - meatRatio.coerceIn(0f, 1f))).coerceIn(0f, 1f) * s).coerceIn(0f, 1f)
        val m = ((2f * meatRatio.coerceIn(0f, 1f)).coerceIn(0f, 1f) * s).coerceIn(0f, 1f)
        return invoke(
            imageUrls = imageUrls,
            stapleIntake = s,
            vegIntake = v,
            meatIntake = m,
            insulinType = insulinType,
            bloodSugarStart = bloodSugarStart,
        )
    }

    /**
     * 两阶段 Detect-then-Estimate + 端侧裁切主入口。
     */
    suspend operator fun invoke(
        imageUrls: List<String>,
        stapleIntake: Float = 1.0f,
        vegIntake: Float = 1.0f,
        meatIntake: Float = 1.0f,
        insulinType: InsulinType,
        bloodSugarStart: Float = AlgorithmConstants.DEFAULT_BLOOD_SUGAR_START,
        preMealBgOptional: Float? = null,
        kUser: Float = AlgorithmConstants.K_USER_DEFAULT,
        carbRatioFactor: Float = AlgorithmConstants.CARB_RATIO_FACTOR_DEFAULT,
        manualStapleCarbsG: Float = 0f,
        stressTags: Set<PhysiologicalStressTag> = emptySet(),
        actualInsulinDoseIU: Float? = null,
        mealTimestampMillis: Long = System.currentTimeMillis(),
        onStageChange: (VisionAnalysisStage) -> Unit = {},
    ): NetworkResult<AnalyzeFoodResult> {
        if (imageUrls.isEmpty()) {
            return NetworkResult.Error(message = "No images provided.")
        }

        // === Round 1: Detect 餐具定位、三分类及 Bounding Box 识别 ===
        onStageChange(VisionAnalysisStage.STAGE_1_DETECT_AND_CROP)
        Log.i(TAG, "===== Stage 1: 全图菜品定位与坐标识别 (${imageUrls.size} 张图片) =====")
        val stage1Result = when (val resp1 = aiRepository.recognizeDishesJson(imageUrls, STAGE1_DETECT_PROMPT)) {
            is NetworkResult.Success -> {
                try {
                    gson.fromJson(resp1.data, DishRecognitionResult::class.java)?.sanitized()
                } catch (e: Exception) {
                    Log.w(TAG, "Stage 1 JSON解析异常，将回退单轮全量识别: ${e.message}")
                    null
                }
            }
            is NetworkResult.Error -> return resp1
        }

        // 若 Stage 1 成功识别到菜品列表，执行端侧裁切 + Stage 2 单菜精算
        val finalRecognition: DishRecognitionResult? = if (stage1Result != null && stage1Result.dishes.isNotEmpty()) {
            val croppedDishes = stage1Result.dishes.mapIndexed { idx, dish ->
                val imgIdx = dish.imageIndex.coerceIn(0, imageUrls.lastIndex)
                val sourceUri = imageUrls[imgIdx]
                val cropUri = bitmapCropper?.cropDish(
                    imageUriString = sourceUri,
                    box = dish.resolvedBoundingBox(),
                    dishIndex = idx,
                )
                dish.copy(croppedImagePath = cropUri, imageIndex = imgIdx)
            }

            // Stage 2: 将裁切出的单菜大图（或原图兜底）随餐具锚定描述送入精算
            onStageChange(VisionAnalysisStage.STAGE_2_ESTIMATE_AND_PREDICT)
            val stage2Images = croppedDishes.map { it.croppedImagePath ?: imageUrls[it.imageIndex] }.distinct()
            val stage2Prompt = buildStage2EstimatePrompt(croppedDishes)
            Log.i(TAG, "===== Stage 2: 裁切单菜聚焦精算 (${croppedDishes.size} 道菜, ${stage2Images.size} 张局部图) =====")

            val stage2Result = when (val resp2 = aiRepository.recognizeDishesJson(stage2Images, stage2Prompt)) {
                is NetworkResult.Success -> {
                    try {
                        gson.fromJson(resp2.data, DishRecognitionResult::class.java)?.sanitized()
                    } catch (e: Exception) {
                        Log.w(TAG, "Stage 2 JSON解析异常: ${e.message}")
                        null
                    }
                }
                is NetworkResult.Error -> {
                    Log.w(TAG, "Stage 2 请求失败(${resp2.message})，回退单轮全图识别")
                    null
                }
            }

            if (stage2Result != null && stage2Result.dishes.isNotEmpty()) {
                val mergedDishes = stage2Result.dishes.mapIndexed { idx, estDish ->
                    val matchedCrop = croppedDishes.firstOrNull {
                        it.dishName.equals(estDish.dishName, ignoreCase = true)
                    } ?: croppedDishes.getOrNull(idx)
                    estDish.copy(
                        imageIndex = matchedCrop?.imageIndex ?: estDish.imageIndex,
                        box2d = matchedCrop?.box2d ?: estDish.box2d,
                        boundingBox = matchedCrop?.boundingBox ?: estDish.boundingBox,
                        croppedImagePath = matchedCrop?.croppedImagePath,
                        containerDesc = matchedCrop?.containerDesc ?: estDish.containerDesc,
                        category = estDish.category ?: matchedCrop?.category,
                    )
                }
                DishRecognitionResult(
                    dishes = mergedDishes,
                    coinDetected = false,
                    overallConfidence = stage2Result.overallConfidence,
                )
            } else {
                // Stage 2 失败时降级执行完整单轮兜底
                runFallbackSinglePass(imageUrls)
            }
        } else {
            onStageChange(VisionAnalysisStage.STAGE_2_ESTIMATE_AND_PREDICT)
            runFallbackSinglePass(imageUrls)
        }

        if (finalRecognition == null || finalRecognition.dishes.isEmpty()) {
            return NetworkResult.Error(message = "Failed to recognize dishes from images.")
        }

        return analyzeParsedResult(
            recognitionResult = finalRecognition,
            stapleIntake = stapleIntake,
            vegIntake = vegIntake,
            meatIntake = meatIntake,
            insulinType = insulinType,
            bloodSugarStart = bloodSugarStart,
            preMealBgOptional = preMealBgOptional,
            kUser = kUser,
            carbRatioFactor = carbRatioFactor,
            manualStapleCarbsG = manualStapleCarbsG,
            stressTags = stressTags,
            actualInsulinDoseIU = actualInsulinDoseIU,
            mealTimestampMillis = mealTimestampMillis,
        )
    }

    private suspend fun runFallbackSinglePass(imageUrls: List<String>): DishRecognitionResult? {
        return when (val fallback = aiRepository.recognizeDishesJson(imageUrls, FOOD_ANALYSIS_PROMPT)) {
            is NetworkResult.Success -> try {
                gson.fromJson(fallback.data, DishRecognitionResult::class.java)?.sanitized()
            } catch (_: Exception) {
                null
            }
            is NetworkResult.Error -> null
        }
    }

    suspend fun recalculate(
        recognitionResult: DishRecognitionResult,
        meatRatio: Float,
        intakePercent: Float,
        insulinType: InsulinType,
        bloodSugarStart: Float,
    ): NetworkResult<AnalyzeFoodResult> {
        val s = intakePercent.coerceIn(0f, 1f)
        val v = ((2f * (1f - meatRatio.coerceIn(0f, 1f))).coerceIn(0f, 1f) * s).coerceIn(0f, 1f)
        val m = ((2f * meatRatio.coerceIn(0f, 1f)).coerceIn(0f, 1f) * s).coerceIn(0f, 1f)
        return analyzeParsedResult(
            recognitionResult = recognitionResult,
            stapleIntake = s,
            vegIntake = v,
            meatIntake = m,
            insulinType = insulinType,
            bloodSugarStart = bloodSugarStart,
        )
    }

    suspend fun recalculate(
        recognitionResult: DishRecognitionResult,
        stapleIntake: Float = 1.0f,
        vegIntake: Float = 1.0f,
        meatIntake: Float = 1.0f,
        insulinType: InsulinType,
        bloodSugarStart: Float,
        preMealBgOptional: Float? = null,
        kUser: Float = AlgorithmConstants.K_USER_DEFAULT,
        carbRatioFactor: Float = AlgorithmConstants.CARB_RATIO_FACTOR_DEFAULT,
        manualStapleCarbsG: Float = 0f,
        stressTags: Set<PhysiologicalStressTag> = emptySet(),
        actualInsulinDoseIU: Float? = null,
        mealTimestampMillis: Long = System.currentTimeMillis(),
    ): NetworkResult<AnalyzeFoodResult> {
        return analyzeParsedResult(
            recognitionResult = recognitionResult,
            stapleIntake = stapleIntake,
            vegIntake = vegIntake,
            meatIntake = meatIntake,
            insulinType = insulinType,
            bloodSugarStart = bloodSugarStart,
            preMealBgOptional = preMealBgOptional,
            kUser = kUser,
            carbRatioFactor = carbRatioFactor,
            manualStapleCarbsG = manualStapleCarbsG,
            stressTags = stressTags,
            actualInsulinDoseIU = actualInsulinDoseIU,
            mealTimestampMillis = mealTimestampMillis,
            fetchAiReminders = false,
        )
    }

    suspend fun analyzeParsedResult(
        recognitionResult: DishRecognitionResult,
        meatRatio: Float,
        intakePercent: Float,
        insulinType: InsulinType,
        bloodSugarStart: Float,
    ): NetworkResult<AnalyzeFoodResult> {
        val s = intakePercent.coerceIn(0f, 1f)
        val v = ((2f * (1f - meatRatio.coerceIn(0f, 1f))).coerceIn(0f, 1f) * s).coerceIn(0f, 1f)
        val m = ((2f * meatRatio.coerceIn(0f, 1f)).coerceIn(0f, 1f) * s).coerceIn(0f, 1f)
        return analyzeParsedResult(
            recognitionResult = recognitionResult,
            stapleIntake = s,
            vegIntake = v,
            meatIntake = m,
            insulinType = insulinType,
            bloodSugarStart = bloodSugarStart,
        )
    }

    suspend fun analyzeParsedResult(
        recognitionResult: DishRecognitionResult,
        stapleIntake: Float = 1.0f,
        vegIntake: Float = 1.0f,
        meatIntake: Float = 1.0f,
        insulinType: InsulinType,
        bloodSugarStart: Float,
        preMealBgOptional: Float? = null,
        kUser: Float = AlgorithmConstants.K_USER_DEFAULT,
        carbRatioFactor: Float = AlgorithmConstants.CARB_RATIO_FACTOR_DEFAULT,
        manualStapleCarbsG: Float = 0f,
        stressTags: Set<PhysiologicalStressTag> = emptySet(),
        actualInsulinDoseIU: Float? = null,
        mealTimestampMillis: Long = System.currentTimeMillis(),
        fetchAiReminders: Boolean = true,
    ): NetworkResult<AnalyzeFoodResult> = coroutineScope {
        // 若菜品本身只给出了 dish-level 宏观数值而无 ingredients，则构造兜底单项确保流水线通用
        val safeRecognition = recognitionResult.sanitized()
        val normalizedDishes = safeRecognition.dishes.map { dish ->
            if (dish.ingredients.isNotEmpty()) {
                dish
            } else {
                val catLabel = dish.resolvedCategory().label
                dish.copy(
                    ingredients = listOf(
                        Ingredient(
                            name = dish.dishName,
                            category = catLabel,
                            weightG = 150f,
                            cookingMethod = "炒",
                            giValue = dish.giValue ?: if (dish.resolvedCategory() == FoodCategory.STAPLE) 70f else 30f,
                            carbsG = dish.carbsG,
                            fatG = dish.fatG,
                            proteinG = dish.proteinG,
                        )
                    )
                )
            }
        }
        val effectiveRecognition = safeRecognition.copy(dishes = normalizedDishes)
        val ingredients = normalizedDishes.flatMap { it.ingredients }
        if (ingredients.isEmpty()) {
            return@coroutineScope NetworkResult.Error(message = "No ingredients found from AI recognition.")
        }

        // 后台核验碳水密度与防幻觉边界（不在前端 UI 展示每 100g 数值）
        val baseCarbDeferred = ingredients.map { ingredient ->
            async {
                val carbRes = nutritionRepository.getCarbsPer100g(ingredient.name, ingredient.nameEn)
                ingredient.name to carbRes
            }
        }.awaitAll()

        val baseCarbMap = mutableMapOf<String, Float>()
        for ((name, result) in baseCarbDeferred) {
            when (result) {
                is NetworkResult.Success -> baseCarbMap[name] = result.data
                is NetworkResult.Error -> {
                    val local = BuiltInCarbFallback.lookup(name)
                    if (local != null) {
                        baseCarbMap[name] = local
                    } else {
                        baseCarbMap[name] = 5f
                    }
                }
            }
        }

        val correctionMap = ingredients
            .map { it.cookingMethod }
            .filter { !it.isNullOrBlank() }
            .distinct()
            .associateWith { method ->
                cookingMethodDao.getByMethod(method)?.correctionValue ?: 0f
            }

        // 对 Stage 2 VLM 直出的 ingredient.carbsG 做合理性防爆碳检查（如冰粉/鸡蛋被明显夸大时按权威比例纠偏）
        val sanitizedDishes = normalizedDishes.map { dish ->
            dish.copy(
                ingredients = dish.ingredients.map { ing ->
                    val rawDirect = ing.carbsG
                    if (rawDirect != null && ing.weightG > 0f) {
                        val localDensity = BuiltInCarbFallback.lookup(ing.name)
                        if (localDensity != null) {
                            val expected = localDensity * ing.weightG / 100f
                            if (localDensity <= 5f && rawDirect > maxOf(12f, expected * 2.5f)) {
                                ing.copy(carbsG = expected)
                            } else {
                                ing
                            }
                        } else {
                            ing
                        }
                    } else {
                        ing
                    }
                }
            )
        }
        val cleanRecognition = effectiveRecognition.copy(dishes = sanitizedDishes)
        val cleanIngredients = sanitizedDishes.flatMap { it.ingredients }

        val details = carbAndGiCalculator.calculateIngredientCarbs(
            ingredients = cleanIngredients,
            baseCarbsPer100g = baseCarbMap,
            cookingCorrectionsPer100g = correctionMap,
        )
        val summary = carbAndGiCalculator.summarizeByCategory(details)

        val safeStapleIntake = stapleIntake.coerceIn(0f, 1f)
        val safeVegIntake = vegIntake.coerceIn(0f, 1f)
        val safeMeatIntake = meatIntake.coerceIn(0f, 1f)
        val safeManualStaple = maxOf(0f, manualStapleCarbsG) * safeStapleIntake
        val stapleCarbsFromDishes = summary.staple.totalCarbsG * safeStapleIntake
        val stapleTotal = stapleCarbsFromDishes + safeManualStaple
        val otherTotal = summary.vegetable.totalCarbsG * safeVegIntake +
            summary.meat.totalCarbsG * safeMeatIntake
        val totalCarbIntake = stapleTotal + otherTotal

        // 加权 GI（纳入按主食比例缩放后的补充主食默认 GI=72）
        val dishWeightedGi = carbAndGiCalculator.calculateWeightedGi(
            details = details,
            stapleIntake = safeStapleIntake,
            vegIntake = safeVegIntake,
            meatIntake = safeMeatIntake,
        )
        val dishCarbSum = stapleCarbsFromDishes + otherTotal
        val weightedGi = if (safeManualStaple > 0f && totalCarbIntake > 0f) {
            ((dishWeightedGi * dishCarbSum + 72f * safeManualStaple) / totalCarbIntake).coerceIn(0f, 100f)
        } else {
            dishWeightedGi
        }

        // 按三类实际摄入比例统计脂肪与蛋白总量，驱动胃排空延迟建模
        val totalFatG = sanitizedDishes.sumOf { d ->
            val dishFactor = when (d.resolvedCategory()) {
                FoodCategory.STAPLE -> safeStapleIntake
                FoodCategory.VEGETABLE -> safeVegIntake
                FoodCategory.MEAT -> safeMeatIntake
            }
            val rawFat = d.fatG ?: d.ingredients.sumOf { (it.fatG ?: 2f).toDouble() }.toFloat()
            (rawFat * dishFactor).toDouble()
        }.toFloat()
        val totalProteinG = sanitizedDishes.sumOf { d ->
            val dishFactor = when (d.resolvedCategory()) {
                FoodCategory.STAPLE -> safeStapleIntake
                FoodCategory.VEGETABLE -> safeVegIntake
                FoodCategory.MEAT -> safeMeatIntake
            }
            val rawProtein = d.proteinG ?: d.ingredients.sumOf { (it.proteinG ?: 4f).toDouble() }.toFloat()
            (rawProtein * dishFactor).toDouble()
        }.toFloat()

        val confidence = EstimateConfidence.from(cleanRecognition.overallConfidence ?: sanitizedDishes.firstOrNull()?.confidence)

        val prediction = glucosePredictionEngine.predict(
            stapleCarbsG = stapleTotal,
            otherCarbsG = otherTotal,
            fatG = totalFatG,
            proteinG = totalProteinG,
            giAvg = weightedGi,
            kUser = kUser,
            carbRatioFactor = carbRatioFactor,
            mealTimestampMillis = mealTimestampMillis,
            stressTags = stressTags,
            confidence = confidence,
            preMealBg = preMealBgOptional ?: bloodSugarStart,
            actualInsulinDoseIU = actualInsulinDoseIU,
        )

        val insulinBand = insulinBandCalculator.calculate(
            insulinType = insulinType,
            totalCarbIntake = totalCarbIntake,
            carbRatioFactor = carbRatioFactor,
            stressFactor = PhysiologicalStressTag.combinedFactor(stressTags),
        )

        val focusPeriods = focusPeriodAnalyzer.analyze(prediction.points)
        val reminders = if (!fetchAiReminders || focusPeriods.isEmpty()) {
            emptyList()
        } else {
            try {
                when (val reminderResult = aiRepository.generateReminderText(focusPeriodAnalyzer.buildReminderPrompt(focusPeriods))) {
                    is NetworkResult.Success -> FocusPeriodAnalyzer.cleanReminderLines(reminderResult.data.lines())
                    is NetworkResult.Error -> emptyList()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
        }

        // 排序：STAPLE 主食菜品卡片置顶
        val sortedDishes = sanitizedDishes.sortedBy { dish ->
            when (dish.resolvedCategory()) {
                FoodCategory.STAPLE -> 0
                FoodCategory.MEAT -> 1
                FoodCategory.VEGETABLE -> 2
            }
        }

        NetworkResult.Success(
            AnalyzeFoodResult(
                totalCarbIntake = totalCarbIntake,
                stapleCarbsG = stapleTotal,
                weightedGi = weightedGi,
                confidence = confidence,
                bloodSugarPrediction = prediction,
                insulinBand = insulinBand,
                focusPeriods = focusPeriods,
                reminders = reminders,
                recognitionResult = cleanRecognition.copy(dishes = sortedDishes),
                ingredientCarbsMap = baseCarbMap,
            )
        )
    }

    companion object {
        val STAGE1_DETECT_PROMPT = """
            你是一位临床营养视觉定位专家。这是【两阶段识别流程的第一阶段：餐具定位与菜品分区】。
            请识别用户提供的餐盘图片（共 1~6 张，按顺序编号 image_index 从 0 开始）中的所有独立容器、菜品与主食。
            【严格要求】：
            1. 寻找画面中的隐式参照物（如常规饭碗/加粉小碗直径 11-13cm、店售大汤碗直径 17-22cm、筷子约 22cm、汤勺头宽约 4cm、常见餐盘 22cm），在 container_desc 中写明容器大小与装填饱满度（如“大号深汤碗约20cm满碗”或“独立白瓷小碗装满续粉/续面”）。
            2. 【多碗/加面独立拆分（极其重要）】：若画面中同时存在主食主碗（如螺蛳粉、牛肉面、盖浇饭）与旁边的额外小碗/碟（如加粉、续面、另配米饭、配菜碟），必须按不同容器逐一独立输出多条 dish，分别框出各自的 box_2d，严禁合并成一个框或漏掉旁边的续面/加粉小碗！
            3. 强制将每道菜归入三大分类之一：
               - "主食"（涵盖米饭、面条、米粉/细米粉/河粉/米线、螺蛳粉、续面/加粉、粥、馒头/包子/饺子/饼、薯类杂粮、甜品糕点等粉面饭主食）
               - "荤"（肉、禽、蛋、鱼虾海鲜、奶酪）
               - "素"（绿叶蔬菜、瓜茄菌藻、豆腐、冰粉、配菜小碟等低糖菜品）
            4. 为每道菜品输出归一化坐标 box_2d: [ymin, xmin, ymax, xmax]（0~1000 整数坐标），确保完整框出该碗/盘容器。
            5. 思考极简（30字内），只输出合法 JSON，严禁 Markdown 包裹：
               {"dishes":[{"dish_name":"螺蛳粉（主碗）","category":"主食","image_index":0,"box_2d":[120,80,780,680],"container_desc":"大号不锈钢深汤碗(约20cm)，汤面下沉有大量米粉及腐竹配料"},{"dish_name":"续加细米粉（加面小碗）","category":"主食","image_index":0,"box_2d":[90,690,410,960],"container_desc":"旁侧白色小碗(约12cm)装满纯熟米粉"}]}
        """.trimIndent()

        fun buildStage2EstimatePrompt(stage1Dishes: List<Dish>): String {
            val contextLines = stage1Dishes.joinToString("\n") { d ->
                "- ${d.dishName} (分类: ${d.category ?: d.resolvedCategory().label}, 容器参照: ${d.containerDesc ?: "常规餐具"})"
            }
            return """
                你是一位糖尿病临床营养专家。这是【两阶段识别流程的第二阶段：聚焦精算】。
                第一阶段已定位并裁切出以下菜品：
                $contextLines

                【核心精算原则（严防汤粉面与主食严重低估）】：
                1. 主食精度优先（防低估）：对【粉、面、饭、粥、包点、薯类、甜汤汁】等 STAPLE 主食重点核准实际净碳水贡献；蔬菜与肉蛋仅需合理估算。
                2. 【汤粉/汤面被遮挡容积校准（必读）】：螺蛳粉、米线、拉面、牛肉面、酸辣粉等常装于 17~22cm 深汤碗中，表面虽被红油汤汁、炸腐竹、酸笋、花生或肉片覆盖，但碗底浸有厚实粉面：
                   - 餐饮大碗汤粉/汤面中浸没的熟米粉/熟面条净重通常为 250~400g（熟米粉约 25g 碳水/100g，熟面条约 24.7g/100g，仅主碗粉面本身即贡献 60~100g 碳水），严禁因只看到表面局部而按 100~150g 轻估！
                   - 旁侧独立“续面/加粉/额外米饭”小碗（11~13cm 装满）通常含熟粉面 150~240g（额外贡献 38~62g 碳水），必须独立按满碗熟重算入主食；若既有大碗螺蛳粉又有续面，总碳水通常在 95~155g 区间。
                   - 常规 11~12cm 饭碗平碗熟米饭 150g（约 43g 碳水），高尖满碗 200~240g（57~69g 碳水）。
                3. 直接给出每道菜及各主要食材在这顿餐中的【实际估算净重 weight_g（熟重克）】、【实际贡献碳水 carbs_g（克）】、【脂肪 fat_g】、【蛋白质 protein_g】与预估升糖指数 gi_value。
                4. 特殊中餐校准：红糖冰粉中冰粉主体 99% 是水（1.5g/100g 碳水），红糖浆单独按 10~15g 计算；紫菜蛋花汤中干紫菜按泡发前 2~5g 干重估算；咸味凉粉按 9.2g/100g 估算；炸腐竹/油豆腐皮以大豆蛋白油脂为主，碳水按约 10g/100g 估算。
                5. 评估整体估重置信度 confidence：仅限 "HIGH"、"MEDIUM"、"LOW"。
                6. 仅输出标准 JSON，严禁 Markdown 代码块：
                   {"confidence":"HIGH","dishes":[{"dish_name":"螺蛳粉（主碗）","category":"主食","carbs_g":76.0,"fat_g":18.0,"protein_g":14.0,"gi_value":58,"ingredients":[{"name":"细米粉","name_en":"cooked rice noodles","category":"主食","weight_g":280,"carbs_g":70.0,"fat_g":1.0,"protein_g":5.0,"cooking_method":"煮","gi_value":58},{"name":"炸腐竹","name_en":"fried tofu skin","category":"素","weight_g":20,"carbs_g":2.0,"fat_g":9.0,"protein_g":6.0,"cooking_method":"油炸","gi_value":30}]}]}
            """.trimIndent()
        }

        val FOOD_ANALYSIS_PROMPT = """
            你是一位专业的糖尿病营养与代谢专家。请直接分析用户提供的餐盘图片中的所有容器、菜品、汤品、甜品与主食。
            【重要原则】：无需寻找或参考硬币等外置标尺，请直接根据画面中餐具直径（常规饭碗/加粉小碗 11~13cm、深汤面碗 17~22cm、筷子约 22cm、汤勺头宽约 4cm）与容器深浅饱满度直接判断估算熟重分量。若图中包含多个碗盘（如一大碗汤粉面 + 一小碗续面/加粉/加饭），必须逐一识别拆分且全部纳入！
            思考过程必须极度精简（50字内迅速确定菜品与分量），思考完成后立即输出合法的标准 JSON，严禁输出任何 Markdown 格式包裹（如 ```json）或说明文字。
            
            输出规范与要求：
            1. 分量判断：直接依据餐具视觉比例，合理估算每道菜与食材的净重（克）。
            2. 语言规范：所有菜品名称与食材名称必须全部使用标准【中文】。
            3. 每个食材项必须包含：
               - name: 中文食材名（例如：“西红柿”、“鸡蛋”、“米饭”、“细米粉”、“续加细米粉”、“瘦猪肉”、“西兰花”、“冰粉”、“红糖”、“紫菜”）
               - name_en: 对应 USDA/营养库英文检索词（例如：“tomato”、“whole egg”、“cooked rice”、“cooked rice noodles”、“cooked noodles”、“pork”、“broccoli”、“bingfen”、“brown sugar”、“cooked seaweed”）
               - category: 分类（仅限三类："主食"、"素" 或 "荤"；粉面饭粥包点薯类及续面加粉等高碳水食物归入"主食"，绿叶蔬菜瓜果菌菇豆制品配菜归入"素"，肉类水产蛋类归入"荤"）
               - weight_g: 估算克重数值（整数或浮点数）
               - cooking_method: 烹饪方式（仅限中文："炒", "蒸", "煮", "红烧", "爆炒", "油炸", "凉拌", "烤", "煲汤", "白灼", "生食"）
               - gi_value: 升糖指数预估值（0-100 数值）
            4. 特殊食材精准辨识与检索规范（极重要，严格执行）：
               - 【汤粉/汤面及续面加粉防低估规范】：螺蛳粉、米线、牛肉面、酸辣粉、拉面等大深汤碗（17~22cm）表面的红油、腐竹、酸笋等浇头会遮挡碗底大量粉面，常规一整碗浸没熟粉/面重通常达 250~400g（不可误按 120g 浅估）；若旁边另放一碗“加面/续粉/小碗米饭”（11~13cm 装满），需单独拆出并计入额外 150~240g 熟粉面；name_en 使用 "cooked rice noodles" 或 "cooked noodles"。
               - 【冰粉（手搓冰粉、红糖冰粉）辨识规范】：透明凝胶泡红糖水属甜品冰粉，99% 是水分，拆分为 "冰粉" (bingfen, 1.5g/100g) 与 "红糖" (brown sugar, 10~15g)。
               - 【凉粉/凉皮/魔芋（高水分淀粉凝胶小吃）】：凉粉、凉皮、魔芋/魔芋豆腐含水量达90%，碳水密度约8-10%，食材 name 设为“凉粉”/“魔芋”，name_en 设为“liangfen”、“starch jelly”或“konjac”，严禁使用生淀粉（corn starch）词汇。
               - 【汤品干货泡发食材（紫菜/海带、裙带菜、木耳、虾皮等）】：必须按【泡发前干重当量】估算（例如一碗普通紫菜蛋花汤中的紫菜干重通常仅 2-5g）；name_en 使用 "cooked seaweed" 或 "seaweed soup"。
               - 【熟食主食类（粉面饭等）】：必须按熟重估算，name_en 明确使用熟主食词（如 "cooked rice", "cooked rice noodles", "cooked noodles", "steamed bun"）。
            5. 最多识别 6 道菜品或主食组合。
            6. 输出格式：
               {"confidence":"MEDIUM","dishes":[{"dish_name":"中文菜名","category":"素","ingredients":[{"name":"西红柿","name_en":"tomato","category":"素","weight_g":150,"cooking_method":"炒","gi_value":30}]}]}
        """.trimIndent()
    }
}
