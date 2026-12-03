package com.example.diabetesassistant.camera

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.diabetesassistant.data.local.BuiltInCarbFallback
import com.example.diabetesassistant.data.local.entity.FoodRecord
import com.example.diabetesassistant.data.local.entity.FoodRecordStatus
import com.example.diabetesassistant.data.local.preferences.UserPreferencesDataSource
import com.example.diabetesassistant.data.model.DishRecognitionResult
import com.example.diabetesassistant.data.model.InsulinType
import com.example.diabetesassistant.data.remote.NetworkResult
import com.example.diabetesassistant.data.repository.FoodRecordRepository
import com.example.diabetesassistant.data.repository.UserRepository
import com.example.diabetesassistant.domain.algorithm.AlgorithmConstants
import com.example.diabetesassistant.domain.algorithm.BloodSugarPoint
import com.example.diabetesassistant.domain.algorithm.BloodSugarPrediction
import com.example.diabetesassistant.domain.algorithm.EstimateConfidence
import com.example.diabetesassistant.domain.algorithm.FocusPeriod
import com.example.diabetesassistant.domain.algorithm.GammaParams
import com.example.diabetesassistant.domain.algorithm.GlucosePredictionEngine
import com.example.diabetesassistant.domain.algorithm.InsulinBandCalculator
import com.example.diabetesassistant.domain.algorithm.InsulinBandResult
import com.example.diabetesassistant.domain.algorithm.InsulinTiming
import com.example.diabetesassistant.domain.algorithm.PhysiologicalStressTag
import com.example.diabetesassistant.domain.algorithm.PostMealFeedbackStatus
import com.example.diabetesassistant.domain.usecase.AnalyzeFoodUseCase
import com.example.diabetesassistant.domain.usecase.VisionAnalysisStage
import com.example.diabetesassistant.notification.PostMealNotificationHelper
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "Diabetes|CameraVM"

data class ArchiveDetailUiState(
    val imageUri: String = "",
    val stagedImages: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val analysisStage: VisionAnalysisStage = VisionAnalysisStage.STAGE_1_DETECT_AND_CROP,
    val isRecalculating: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val totalCarbIntake: Float = 0f,
    val weightedGi: Float = 0f,
    val bloodSugarPrediction: BloodSugarPrediction? = null,
    val insulinBand: InsulinBandResult? = null,
    val focusPeriods: List<FocusPeriod> = emptyList(),
    val reminders: List<String> = emptyList(),
    val stapleIntake: Float = 1.0f,
    val vegIntake: Float = 1.0f,
    val meatIntake: Float = 1.0f,
    val meatRatio: Float = 0.5f,
    val intakePercent: Float = 1.0f,
    val bloodSugarStart: Float = AlgorithmConstants.DEFAULT_BLOOD_SUGAR_START,
    val preMealBgOptional: Float? = null,
    val manualStapleCarbsG: Float = 0f,
    val stressTags: Set<PhysiologicalStressTag> = emptySet(),
    val actualInsulinDoseIU: Float? = null,
    val insulinTiming: InsulinTiming = InsulinTiming.PRE_MEAL,
    val insulinType: InsulinType = InsulinType.RAPID,
    val confidence: EstimateConfidence = EstimateConfidence.MEDIUM,
    val kUser: Float = AlgorithmConstants.K_USER_DEFAULT,
    val carbRatioFactor: Float = AlgorithmConstants.CARB_RATIO_FACTOR_DEFAULT,
    val effectiveIcr: Float = AlgorithmConstants.CARB_RATIO,
    val calibrationBaseKUser: Float? = null,
    val calibrationBaseCarbRatioFactor: Float? = null,
    val calibrationBaseCount: Int? = null,
    val postMealFeedbackStatus: PostMealFeedbackStatus = PostMealFeedbackStatus.PENDING,
    val postMealActualBg: Float? = null,
    val calibrationSummary: String? = null,
    val savedFoodRecordId: Long? = null,
    val recordDate: Long? = null,
    val recognitionResult: DishRecognitionResult? = null,
    val ingredientCarbsMap: Map<String, Float> = emptyMap(),
)

@HiltViewModel
class CameraRecognitionViewModel @Inject constructor(
    private val analyzeFoodUseCase: AnalyzeFoodUseCase,
    private val foodRecordRepository: FoodRecordRepository,
    @ApplicationContext private val context: Context,
    private val userRepository: UserRepository? = null,
    private val userPreferencesDataSource: UserPreferencesDataSource? = null,
    private val glucosePredictionEngine: GlucosePredictionEngine = GlucosePredictionEngine(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArchiveDetailUiState())
    val uiState: StateFlow<ArchiveDetailUiState> = _uiState.asStateFlow()

    private val gson = Gson()
    private val insulinBandCalculator = InsulinBandCalculator()

    private var cachedRecognitionResult: DishRecognitionResult? = null
    private var recalcDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            refreshCalibrationProfile()
        }
    }

    private suspend fun refreshCalibrationProfile() {
        runCatching {
            val userId = userPreferencesDataSource?.signedInUserIdFlow?.firstOrNull()
            val profile = if (userId != null) userRepository?.getHealthProfile(userId) else null
            val timingRaw = userPreferencesDataSource?.preferredInsulinTimingFlow?.firstOrNull()
            val kUser = (profile?.kUser ?: glucosePredictionEngine.coldStartKUser(profile?.age))
                .coerceIn(AlgorithmConstants.K_USER_MIN, AlgorithmConstants.K_USER_MAX)
            val carbFactor = (profile?.carbRatioFactor ?: AlgorithmConstants.CARB_RATIO_FACTOR_DEFAULT)
                .coerceIn(AlgorithmConstants.CARB_RATIO_FACTOR_MIN, AlgorithmConstants.CARB_RATIO_FACTOR_MAX)
            val timing = InsulinTiming.from(timingRaw)
            val effectiveIcr = (AlgorithmConstants.CARB_RATIO * carbFactor).coerceIn(3f, 36f)
            _uiState.update {
                it.copy(
                    kUser = kUser,
                    carbRatioFactor = carbFactor,
                    effectiveIcr = effectiveIcr,
                    insulinTiming = timing,
                )
            }
        }
    }

    fun setCapturedImage(uri: String) {
        Log.i(TAG, "设置图片URI: $uri")
        _uiState.update { it.copy(imageUri = uri, stagedImages = listOf(uri)) }
    }

    fun addStagedImage(uri: String) {
        if (uri.isBlank()) return
        _uiState.update { current ->
            val updated = (current.stagedImages + uri).distinct().take(6)
            current.copy(stagedImages = updated, imageUri = updated.joinToString("|"))
        }
    }

    fun addStagedImages(uris: List<String>) {
        if (uris.isEmpty()) return
        _uiState.update { current ->
            val updated = (current.stagedImages + uris).distinct().take(6)
            current.copy(stagedImages = updated, imageUri = updated.joinToString("|"))
        }
    }

    fun removeStagedImage(uri: String) {
        _uiState.update { current ->
            val updated = current.stagedImages.filter { it != uri }
            current.copy(stagedImages = updated, imageUri = updated.joinToString("|"))
        }
    }

    fun clearStagedImages() {
        _uiState.update { it.copy(stagedImages = emptyList(), imageUri = "") }
    }

    suspend fun startAnalysis() {
        refreshCalibrationProfile()
        val state = _uiState.value
        val images = if (state.stagedImages.isNotEmpty()) state.stagedImages else listOf(state.imageUri).filter { it.isNotBlank() }
        Log.i(TAG, "===== 开始两阶段视觉分析 (${images.size}张图片) =====")
        if (images.isEmpty()) {
            Log.w(TAG, "图片列表为空，跳过分析")
            return
        }
        _uiState.update {
            it.copy(
                isLoading = true,
                analysisStage = VisionAnalysisStage.STAGE_1_DETECT_AND_CROP,
                error = null,
            )
        }
        try {
            val mealTs = state.recordDate ?: System.currentTimeMillis()
            when (val result = analyzeFoodUseCase(
                imageUrls = images,
                stapleIntake = state.stapleIntake,
                vegIntake = state.vegIntake,
                meatIntake = state.meatIntake,
                insulinType = state.insulinType,
                bloodSugarStart = state.bloodSugarStart,
                preMealBgOptional = state.preMealBgOptional,
                kUser = state.kUser,
                carbRatioFactor = state.carbRatioFactor,
                manualStapleCarbsG = state.manualStapleCarbsG,
                stressTags = state.stressTags,
                actualInsulinDoseIU = state.actualInsulinDoseIU,
                mealTimestampMillis = mealTs,
                onStageChange = { stage ->
                    _uiState.update { it.copy(analysisStage = stage) }
                },
            )) {
                is NetworkResult.Success -> {
                    cachedRecognitionResult = result.data.recognitionResult
                    Log.i(TAG, "分析成功: carb=${result.data.totalCarbIntake}g, GI=${result.data.weightedGi}, conf=${result.data.confidence}")
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            totalCarbIntake = result.data.totalCarbIntake,
                            weightedGi = result.data.weightedGi,
                            confidence = result.data.confidence,
                            bloodSugarPrediction = result.data.bloodSugarPrediction,
                            insulinBand = result.data.insulinBand,
                            effectiveIcr = result.data.insulinBand.effectiveCarbRatio,
                            focusPeriods = result.data.focusPeriods,
                            reminders = result.data.reminders,
                            recognitionResult = result.data.recognitionResult,
                            ingredientCarbsMap = result.data.ingredientCarbsMap,
                        )
                    }
                    autoSaveRecord()
                }
                is NetworkResult.Error -> {
                    Log.e(TAG, "分析失败: ${result.message}")
                    _uiState.update { it.copy(isLoading = false, error = result.message) }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "分析异常: ${e.message}", e)
            _uiState.update { it.copy(isLoading = false, error = e.message ?: "分析失败") }
        }
    }

    fun dismissAnalysisOverlay() {
        _uiState.update { it.copy(isLoading = false, error = null) }
    }

    fun updateManualStapleCarbs(grams: Float) {
        val clamped = grams.coerceIn(0f, 300f)
        if (clamped == _uiState.value.manualStapleCarbsG) return
        _uiState.update { it.copy(manualStapleCarbsG = clamped) }
        debounceRecalculation()
    }

    fun toggleStressTag(tag: PhysiologicalStressTag) {
        _uiState.update { current ->
            val next = if (tag == PhysiologicalStressTag.NONE) {
                emptySet()
            } else {
                val mutable = (current.stressTags - PhysiologicalStressTag.NONE).toMutableSet()
                if (!mutable.add(tag)) mutable.remove(tag)
                mutable.toSet()
            }
            current.copy(stressTags = next)
        }
        debounceRecalculation()
    }

    fun updatePreMealBgOptional(bg: Float?) {
        val clamped = bg?.coerceIn(2.0f, 25.0f)
        _uiState.update {
            it.copy(
                preMealBgOptional = clamped,
                bloodSugarStart = clamped ?: AlgorithmConstants.DEFAULT_BLOOD_SUGAR_START,
            )
        }
        debounceRecalculation()
    }

    fun updateActualInsulinDose(doseIU: Float?) {
        val clamped = doseIU?.takeIf { it >= 0f }?.coerceIn(0f, 80f)
        _uiState.update { it.copy(actualInsulinDoseIU = clamped) }
        debounceRecalculation()
    }

    fun updateInsulinTiming(timing: InsulinTiming) {
        if (timing == _uiState.value.insulinTiming) return
        _uiState.update { it.copy(insulinTiming = timing) }
        viewModelScope.launch {
            runCatching { userPreferencesDataSource?.setPreferredInsulinTiming(timing.name) }
            syncRecordSnapshot(_uiState.value)
        }
    }

    fun updateStapleIntake(intake: Float) {
        val clamped = intake.coerceIn(0f, 1f)
        if (clamped == _uiState.value.stapleIntake) return
        Log.i(TAG, "主食摄入变更: $clamped")
        _uiState.update { it.copy(stapleIntake = clamped) }
        debounceRecalculation()
    }

    fun updateVegIntake(intake: Float) {
        val clamped = intake.coerceIn(0f, 1f)
        if (clamped == _uiState.value.vegIntake) return
        Log.i(TAG, "蔬菜摄入变更: $clamped")
        _uiState.update { it.copy(vegIntake = clamped) }
        debounceRecalculation()
    }

    fun updateMeatIntake(intake: Float) {
        val clamped = intake.coerceIn(0f, 1f)
        if (clamped == _uiState.value.meatIntake) return
        Log.i(TAG, "荤菜摄入变更: $clamped")
        _uiState.update { it.copy(meatIntake = clamped) }
        debounceRecalculation()
    }

    fun updateMeatRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0f, 1f)
        if (clamped == _uiState.value.meatRatio) return
        Log.i(TAG, "荤素比变更: $clamped")
        val currentIntake = _uiState.value.intakePercent
        val v = ((2f * (1f - clamped)).coerceIn(0f, 1f) * currentIntake).coerceIn(0f, 1f)
        val m = ((2f * clamped).coerceIn(0f, 1f) * currentIntake).coerceIn(0f, 1f)
        _uiState.update { it.copy(meatRatio = clamped, vegIntake = v, meatIntake = m) }
        debounceRecalculation()
    }

    fun updateIntakePercent(percent: Float) {
        val clamped = percent.coerceIn(0f, 1f)
        if (clamped == _uiState.value.intakePercent) return
        Log.i(TAG, "摄入比变更: $clamped")
        val mRatio = _uiState.value.meatRatio
        val v = ((2f * (1f - mRatio)).coerceIn(0f, 1f) * clamped).coerceIn(0f, 1f)
        val m = ((2f * mRatio).coerceIn(0f, 1f) * clamped).coerceIn(0f, 1f)
        _uiState.update { it.copy(intakePercent = clamped, stapleIntake = clamped, vegIntake = v, meatIntake = m) }
        debounceRecalculation()
    }

    fun updateBloodSugarStart(bg: Float) {
        val clamped = bg.coerceIn(2.0f, 20.0f)
        if (clamped == _uiState.value.bloodSugarStart) return
        Log.i(TAG, "血糖变更: $clamped")
        _uiState.update { it.copy(bloodSugarStart = clamped) }
        debounceRecalculation()
    }

    fun updateInsulinType(type: InsulinType) {
        if (type == _uiState.value.insulinType) return
        Log.i(TAG, "胰岛素类型变更: $type")
        _uiState.update { it.copy(insulinType = type) }
        debounceRecalculation()
    }

    fun recalculateMetabolism() {
        debounceRecalculation()
    }

    fun loadRecord(recordId: Long) {
        viewModelScope.launch {
            try {
                refreshCalibrationProfile()
                val record = foodRecordRepository.getById(recordId) ?: return@launch
                val parsed = try {
                    gson.fromJson(record.aiJson, AnalysisResultJson::class.java)
                } catch (e: Exception) {
                    null
                }
                val sanitizedRecognition = parsed?.recognitionResult?.sanitized()
                cachedRecognitionResult = sanitizedRecognition
                val staged = record.imagePath.split("|").filter { it.isNotBlank() }
                val baselineBg = parsed?.preMealBgOptional ?: parsed?.bloodSugarStart ?: AlgorithmConstants.DEFAULT_BLOOD_SUGAR_START
                val confidence = EstimateConfidence.from(parsed?.overallConfidence)
                val restoredPoints = parsed?.curvePoints?.map { pt ->
                    if (pt.deltaG == 0f && pt.deltaGUpper == 0f && pt.bloodSugar > baselineBg) {
                        val dg = (pt.bloodSugar - baselineBg).coerceAtLeast(0f)
                        val half = confidence.bandHalfWidth
                        pt.copy(
                            deltaG = dg,
                            deltaGLower = dg * (1f - half),
                            deltaGUpper = dg * (1f + half),
                            bloodSugarLower = baselineBg + dg * (1f - half),
                            bloodSugarUpper = baselineBg + dg * (1f + half),
                        )
                    } else {
                        pt
                    }
                }
                val restoredTags = parsed?.stressTags
                    ?.mapNotNull { name -> PhysiologicalStressTag.entries.firstOrNull { it.name == name } }
                    ?.filter { it != PhysiologicalStressTag.NONE }
                    ?.toSet()
                    ?: emptySet()
                val currentProfileTiming = _uiState.value.insulinTiming
                val currentProfileCarbFactor = _uiState.value.carbRatioFactor
                val restoredInsulinType = try {
                    InsulinType.valueOf(parsed?.insulinType ?: "RAPID")
                } catch (e: Exception) {
                    InsulinType.RAPID
                }
                val liveBand = insulinBandCalculator.calculate(
                    insulinType = restoredInsulinType,
                    totalCarbIntake = parsed?.totalCarbIntake ?: 0f,
                    carbRatioFactor = currentProfileCarbFactor,
                    stressFactor = PhysiologicalStressTag.combinedFactor(restoredTags),
                )
                _uiState.update {
                    it.copy(
                        imageUri = record.imagePath,
                        stagedImages = staged,
                        savedFoodRecordId = record.id,
                        recordDate = record.recordDate,
                        totalCarbIntake = parsed?.totalCarbIntake ?: 0f,
                        weightedGi = parsed?.weightedGi ?: 0f,
                        stapleIntake = parsed?.effectiveStapleIntake ?: 1.0f,
                        vegIntake = parsed?.effectiveVegIntake ?: 1.0f,
                        meatIntake = parsed?.effectiveMeatIntake ?: 1.0f,
                        meatRatio = parsed?.effectiveMeatRatio ?: 0.5f,
                        intakePercent = parsed?.effectiveIntakePercent ?: 1.0f,
                        bloodSugarStart = baselineBg,
                        preMealBgOptional = parsed?.preMealBgOptional,
                        manualStapleCarbsG = parsed?.manualStapleCarbsG ?: 0f,
                        stressTags = restoredTags,
                        actualInsulinDoseIU = parsed?.actualInsulinDoseIU,
                        insulinTiming = parsed?.insulinTiming?.let { t -> InsulinTiming.from(t) } ?: currentProfileTiming,
                        confidence = confidence,
                        postMealFeedbackStatus = PostMealFeedbackStatus.from(parsed?.postMealFeedbackStatus),
                        postMealActualBg = parsed?.postMealActualBg,
                        calibrationBaseKUser = parsed?.calibrationBaseKUser,
                        calibrationBaseCarbRatioFactor = parsed?.calibrationBaseCarbRatioFactor,
                        calibrationBaseCount = parsed?.calibrationBaseCount,
                        insulinType = restoredInsulinType,
                        bloodSugarPrediction = if (restoredPoints != null && restoredPoints.isNotEmpty()) {
                            val peakPt = restoredPoints.maxByOrNull { pt -> pt.deltaG }
                            val peak = restoredPoints.maxOfOrNull { pt -> pt.bloodSugar } ?: baselineBg
                            val peakMin = peakPt?.minute ?: 60
                            val peakDg = peakPt?.deltaG ?: (peak - baselineBg).coerceAtLeast(0f)
                            BloodSugarPrediction(
                                points = restoredPoints,
                                gammaParams = GammaParams(1.5f, 20f),
                                peakMinute = peakMin,
                                peakBloodSugar = peak,
                                peakDeltaG = peakDg,
                                peakDeltaGLower = peakPt?.deltaGLower ?: peakDg * (1f - confidence.bandHalfWidth),
                                peakDeltaGUpper = peakPt?.deltaGUpper ?: peakDg * (1f + confidence.bandHalfWidth),
                                confidence = confidence,
                            )
                        } else null,
                        insulinBand = liveBand,
                        effectiveIcr = liveBand.effectiveCarbRatio,
                        focusPeriods = parsed?.focusPeriods ?: emptyList(),
                        reminders = parsed?.reminders ?: emptyList(),
                        recognitionResult = sanitizedRecognition,
                        ingredientCarbsMap = parsed?.ingredientCarbsMap ?: emptyMap(),
                        calibrationSummary = null,
                        isLoading = false,
                        error = null,
                    )
                }
                Log.i(TAG, "已加载真实档案: id=$recordId, carb=${parsed?.totalCarbIntake}g")
                val ingredients = sanitizedRecognition?.dishes?.flatMap { it.ingredients } ?: emptyList()
                val needsHealing = ingredients.any { ingredient ->
                    val cleanName = ingredient.name.trim().lowercase()
                    val cleanEn = ingredient.nameEn?.trim()?.lowercase()
                    val localCarb: Float? = BuiltInCarbFallback.lookup(cleanName)
                        ?: if (!cleanEn.isNullOrBlank()) BuiltInCarbFallback.lookup(cleanEn) else null
                    val saved: Float? = parsed?.ingredientCarbsMap?.get(ingredient.name)
                    localCarb != null && saved != null && kotlin.math.abs(localCarb - saved) > 3.0f
                }
                if (needsHealing) {
                    Log.i(TAG, "检测到历史记录存在异常碳水偏差 (如鸡蛋/凉粉/紫菜历史脏数据)，启动自动校准重算...")
                    runRecalculation()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "加载档案异常: ${e.message}", e)
            }
        }
    }

    fun saveOrUpdateRecord(onComplete: () -> Unit = {}) {
        val state = _uiState.value
        val uri = state.imageUri
        if (uri.isBlank()) {
            Log.w(TAG, "保存跳过: URI为空")
            return
        }
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val realDishName = cachedRecognitionResult?.dishes?.firstOrNull()?.dishName
                    ?.takeIf { it.isNotBlank() }
                    ?: "餐食分析"
                val json = buildSaveJson(state)
                val existingId = state.savedFoodRecordId
                if (existingId != null) {
                    val originalDate = state.recordDate
                        ?: foodRecordRepository.getById(existingId)?.recordDate
                        ?: System.currentTimeMillis()
                    val updated = FoodRecord(
                        id = existingId,
                        imagePath = uri,
                        recordDate = originalDate,
                        dishName = realDishName,
                        aiJson = json,
                        status = FoodRecordStatus.COMPLETED,
                    )
                    foodRecordRepository.update(updated)
                    _uiState.update { it.copy(recordDate = originalDate) }
                    if (state.postMealFeedbackStatus == PostMealFeedbackStatus.PENDING) {
                        schedulePostMealCheckSafely(existingId, realDishName)
                    }
                    Log.i(TAG, "记录已更新(保留原始时间戳): id=$existingId, recordDate=$originalDate")
                } else {
                    val now = System.currentTimeMillis()
                    val record = FoodRecord(
                        imagePath = uri,
                        recordDate = now,
                        dishName = realDishName,
                        aiJson = json,
                        status = FoodRecordStatus.COMPLETED,
                    )
                    val id = foodRecordRepository.create(record)
                    _uiState.update { it.copy(savedFoodRecordId = id, recordDate = now) }
                    schedulePostMealCheckSafely(id, realDishName)
                    Log.i(TAG, "记录已创建: id=$id, recordDate=$now")
                }
                _uiState.update { it.copy(isSaving = false) }
                Toast.makeText(context, "已成功记录至健康档案", Toast.LENGTH_SHORT).show()
                onComplete()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "保存失败: ${e.message}", e)
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    fun resetFlow() {
        cachedRecognitionResult = null
        _uiState.value = ArchiveDetailUiState()
        viewModelScope.launch { refreshCalibrationProfile() }
    }

    private suspend fun autoSaveRecord() {
        val state = _uiState.value
        val uri = state.imageUri
        if (uri.isBlank() || state.savedFoodRecordId != null) return
        try {
            val realDishName = cachedRecognitionResult?.dishes?.firstOrNull()?.dishName
                ?.takeIf { it.isNotBlank() }
                ?: "餐食分析"
            val json = buildSaveJson(state)
            val now = System.currentTimeMillis()
            val record = FoodRecord(
                imagePath = uri,
                recordDate = now,
                dishName = realDishName,
                aiJson = json,
                status = FoodRecordStatus.COMPLETED,
            )
            val id = foodRecordRepository.create(record)
            _uiState.update { it.copy(savedFoodRecordId = id, recordDate = now) }
            schedulePostMealCheckSafely(id, realDishName)
            Log.i(TAG, "自动保存完成: id=$id, recordDate=$now, carb=${state.totalCarbIntake}g")
        } catch (e: Exception) {
            Log.e(TAG, "自动保存失败: ${e.message}", e)
        }
    }

    private fun schedulePostMealCheckSafely(recordId: Long, dishName: String) {
        runCatching {
            PostMealNotificationHelper.schedulePostMealCheck(context, recordId, dishName)
        }.onFailure {
            Log.d(TAG, "跳过餐后通知调度(非Runtime环境): ${it.message}")
        }
    }

    private suspend fun syncRecordSnapshot(state: ArchiveDetailUiState) {
        val existingId = state.savedFoodRecordId ?: return
        runCatching {
            val originalRecord = foodRecordRepository.getById(existingId) ?: return
            val updatedRecord = originalRecord.copy(aiJson = buildSaveJson(state))
            foodRecordRepository.update(updatedRecord)
        }
    }

    private fun buildSaveJson(state: ArchiveDetailUiState): String {
        return gson.toJson(
            AnalysisResultJson(
                totalCarbIntake = state.totalCarbIntake,
                weightedGi = state.weightedGi,
                meatRatio = state.meatRatio,
                intakePercent = state.intakePercent,
                stapleIntake = state.stapleIntake,
                vegIntake = state.vegIntake,
                meatIntake = state.meatIntake,
                insulinType = state.insulinType.name,
                bloodSugarStart = state.bloodSugarStart,
                preMealBgOptional = state.preMealBgOptional,
                manualStapleCarbsG = state.manualStapleCarbsG,
                actualInsulinDoseIU = state.actualInsulinDoseIU,
                insulinTiming = state.insulinTiming.name,
                stressTags = state.stressTags.filter { it != PhysiologicalStressTag.NONE }.map { it.name },
                overallConfidence = state.confidence.name,
                postMealFeedbackStatus = state.postMealFeedbackStatus.name,
                postMealActualBg = state.postMealActualBg,
                calibrationBaseKUser = state.calibrationBaseKUser,
                calibrationBaseCarbRatioFactor = state.calibrationBaseCarbRatioFactor,
                calibrationBaseCount = state.calibrationBaseCount,
                recognitionResult = cachedRecognitionResult,
                curvePoints = state.bloodSugarPrediction?.points,
                insulinBand = state.insulinBand,
                focusPeriods = state.focusPeriods,
                reminders = state.reminders,
                ingredientCarbsMap = state.ingredientCarbsMap,
            )
        )
    }

    fun submitPostMealFeedback(
        status: PostMealFeedbackStatus,
        actualPostMealBg: Float? = null,
    ) {
        viewModelScope.launch {
            val state = _uiState.value
            val userId = runCatching { userPreferencesDataSource?.signedInUserIdFlow?.firstOrNull() }.getOrNull()
            val profile = if (userId != null) runCatching { userRepository?.getHealthProfile(userId) }.getOrNull() else null

            // 同餐单次锚定基线：同一条记录反复点选“平稳/偏低/偏高”时始终以首次校准前的基线重算，绝不重复叠加
            val baseK = state.calibrationBaseKUser ?: profile?.kUser ?: state.kUser
            val baseFactor = state.calibrationBaseCarbRatioFactor ?: profile?.carbRatioFactor ?: state.carbRatioFactor
            val baseCount = state.calibrationBaseCount ?: (profile?.calibrationCount ?: 0)

            val rawPredictedPeakDg = state.bloodSugarPrediction?.peakDeltaG
                ?: (state.bloodSugarPrediction?.peakBloodSugar?.minus(state.bloodSugarStart)?.coerceAtLeast(0.5f))
                ?: 2.5f
            val scaleToBase = if (state.kUser > 0.05f) baseK / state.kUser else 1f
            val basePredictedPeakDg = (rawPredictedPeakDg * scaleToBase).coerceAtLeast(0.5f)
            val stressFactor = PhysiologicalStressTag.combinedFactor(state.stressTags)

            val calResult = glucosePredictionEngine.calibrateFromFeedback(
                currentKUser = baseK,
                currentCarbRatioFactor = baseFactor,
                totalCarbIntake = state.totalCarbIntake,
                predictedPeakDeltaG = basePredictedPeakDg,
                preMealBg = state.preMealBgOptional,
                actualInsulinDoseIU = state.actualInsulinDoseIU,
                feedbackStatus = status,
                actualPostMealBg = actualPostMealBg,
                stressFactor = stressFactor,
            )

            val isSameSubmission = state.calibrationBaseKUser != null &&
                state.postMealFeedbackStatus == status &&
                state.postMealActualBg == actualPostMealBg &&
                kotlin.math.abs(calResult.newKUser - state.kUser) < 0.002f &&
                kotlin.math.abs(calResult.newCarbRatioFactor - state.carbRatioFactor) < 0.002f

            if (isSameSubmission) {
                _uiState.update {
                    it.copy(calibrationSummary = "${calResult.summaryText}（同餐不重复叠加）")
                }
                return@launch
            }

            if (profile != null) {
                runCatching {
                    userRepository?.saveHealthProfile(
                        profile.copy(
                            kUser = calResult.newKUser,
                            carbRatioFactor = calResult.newCarbRatioFactor,
                            calibrationCount = baseCount + 1,
                        )
                    )
                }
            }

            _uiState.update {
                it.copy(
                    kUser = calResult.newKUser,
                    carbRatioFactor = calResult.newCarbRatioFactor,
                    effectiveIcr = calResult.effectiveIcr,
                    calibrationBaseKUser = baseK,
                    calibrationBaseCarbRatioFactor = baseFactor,
                    calibrationBaseCount = baseCount,
                    postMealFeedbackStatus = status,
                    postMealActualBg = actualPostMealBg,
                    calibrationSummary = calResult.summaryText,
                )
            }

            state.savedFoodRecordId?.let { id ->
                runCatching { PostMealNotificationHelper.cancelNotification(context, id) }
            }

            runRecalculation()
        }
    }

    private fun debounceRecalculation() {
        recalcDebounceJob?.cancel()
        recalcDebounceJob = viewModelScope.launch {
            delay(250L)
            reapplyCalibrationIfAlreadySubmitted()
            runRecalculation()
        }
    }

    private suspend fun reapplyCalibrationIfAlreadySubmitted() {
        val state = _uiState.value
        val baseK = state.calibrationBaseKUser ?: return
        if (state.postMealFeedbackStatus == PostMealFeedbackStatus.PENDING) return
        val baseFactor = state.calibrationBaseCarbRatioFactor ?: state.carbRatioFactor
        val baseCount = state.calibrationBaseCount ?: 0

        val rawPredictedPeakDg = state.bloodSugarPrediction?.peakDeltaG
            ?: (state.bloodSugarPrediction?.peakBloodSugar?.minus(state.bloodSugarStart)?.coerceAtLeast(0.5f))
            ?: 2.5f
        val scaleToBase = if (state.kUser > 0.05f) baseK / state.kUser else 1f
        val basePredictedPeakDg = (rawPredictedPeakDg * scaleToBase).coerceAtLeast(0.5f)
        val stressFactor = PhysiologicalStressTag.combinedFactor(state.stressTags)

        val calResult = glucosePredictionEngine.calibrateFromFeedback(
            currentKUser = baseK,
            currentCarbRatioFactor = baseFactor,
            totalCarbIntake = state.totalCarbIntake,
            predictedPeakDeltaG = basePredictedPeakDg,
            preMealBg = state.preMealBgOptional,
            actualInsulinDoseIU = state.actualInsulinDoseIU,
            feedbackStatus = state.postMealFeedbackStatus,
            actualPostMealBg = state.postMealActualBg,
            stressFactor = stressFactor,
        )

        val userId = runCatching { userPreferencesDataSource?.signedInUserIdFlow?.firstOrNull() }.getOrNull()
        val profile = if (userId != null) runCatching { userRepository?.getHealthProfile(userId) }.getOrNull() else null
        if (profile != null) {
            runCatching {
                userRepository?.saveHealthProfile(
                    profile.copy(
                        kUser = calResult.newKUser,
                        carbRatioFactor = calResult.newCarbRatioFactor,
                        calibrationCount = maxOf(profile.calibrationCount, baseCount + 1),
                    )
                )
            }
        }

        _uiState.update {
            it.copy(
                kUser = calResult.newKUser,
                carbRatioFactor = calResult.newCarbRatioFactor,
                effectiveIcr = calResult.effectiveIcr,
                calibrationSummary = calResult.summaryText,
            )
        }
    }

    private suspend fun runRecalculation() {
        val state = _uiState.value
        val parsed = cachedRecognitionResult
        if (parsed == null) {
            val fallbackBand = insulinBandCalculator.calculate(
                insulinType = state.insulinType,
                totalCarbIntake = state.totalCarbIntake,
                carbRatioFactor = state.carbRatioFactor,
                stressFactor = PhysiologicalStressTag.combinedFactor(state.stressTags),
            )
            val updatedState = state.copy(
                insulinBand = fallbackBand,
                effectiveIcr = fallbackBand.effectiveCarbRatio,
            )
            _uiState.value = updatedState
            syncRecordSnapshot(updatedState)
            return
        }
        val currentStaple = state.stapleIntake
        val currentVeg = state.vegIntake
        val currentMeat = state.meatIntake
        val currentBloodSugar = state.preMealBgOptional ?: state.bloodSugarStart
        Log.i(TAG, "===== 211及参数重算: staple=$currentStaple, veg=$currentVeg, meat=$currentMeat, manual=${state.manualStapleCarbsG}g =====")
        _uiState.update { it.copy(isRecalculating = true) }
        try {
            when (val result = analyzeFoodUseCase.recalculate(
                recognitionResult = parsed,
                stapleIntake = currentStaple,
                vegIntake = currentVeg,
                meatIntake = currentMeat,
                insulinType = state.insulinType,
                bloodSugarStart = currentBloodSugar,
                preMealBgOptional = state.preMealBgOptional,
                kUser = state.kUser,
                carbRatioFactor = state.carbRatioFactor,
                manualStapleCarbsG = state.manualStapleCarbsG,
                stressTags = state.stressTags,
                actualInsulinDoseIU = state.actualInsulinDoseIU,
                mealTimestampMillis = state.recordDate ?: System.currentTimeMillis(),
            )) {
                is NetworkResult.Success -> {
                    Log.i(TAG, "重算完成: carb=${result.data.totalCarbIntake}g, GI=${result.data.weightedGi}")
                    val updatedState = _uiState.value.copy(
                        isRecalculating = false,
                        error = null,
                        totalCarbIntake = result.data.totalCarbIntake,
                        weightedGi = result.data.weightedGi,
                        confidence = result.data.confidence,
                        bloodSugarPrediction = result.data.bloodSugarPrediction,
                        insulinBand = result.data.insulinBand,
                        effectiveIcr = result.data.insulinBand.effectiveCarbRatio,
                        focusPeriods = result.data.focusPeriods,
                        reminders = if (result.data.reminders.isNotEmpty()) result.data.reminders else _uiState.value.reminders,
                        recognitionResult = result.data.recognitionResult,
                        ingredientCarbsMap = result.data.ingredientCarbsMap,
                    )
                    _uiState.value = updatedState
                    syncRecordSnapshot(updatedState)
                }
                is NetworkResult.Error -> {
                    Log.e(TAG, "重算失败: ${result.message}")
                    _uiState.update { it.copy(isRecalculating = false, error = result.message) }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "重算异常: ${e.message}", e)
            _uiState.update { it.copy(isRecalculating = false, error = e.message ?: "重新计算失败") }
        }
    }
}
