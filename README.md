# 糖控助手 (GI-Checker) —— 产品规格与系统架构文档

**糖控助手**（包名：`com.example.diabetesassistant`）是一款面向糖尿病患者及血糖管理人群的 Android 移动端饮食评估与餐后代谢辅助管理软件。系统基于**两阶段多模态视觉识别（Detect-then-Estimate）**与**个体化餐后血糖动力学建模（ΔG Kinetics）**，支持免标尺自动解析餐盘影像中的主食与菜品构成、估算净碳水化合物与血糖生成指数（GI），结合个体敏感度系数 $k_{\text{user}}$、生理状态标签与外源胰岛素剂量推演餐后 240 分钟血糖增量置信区间，并通过餐后 4~6 小时通知回访与实注剂量完成**双闭环指数移动平均（EMA）自校准**。所有健康档案、影像数据与校准记录均持久化于本地私有数据库，保障敏感个人健康数据的隐私安全。

---

## 一、 需求识别与产品定位

### 1.1 临床需求背景
在糖尿病医学营养治疗（MNT）的日常实践中，患者进行饮食记录与餐前评估通常面临以下核心需求与难点：

1. **中餐复合容器与遮挡场景的精准估重需求**：中式饮食常见大深汤碗（如螺蛳粉、米线、汤面等表层覆盖配料与红油，主食浸没于汤底）以及主副碗并存（如“主食大碗 + 独立加面/续粉小碗”），单轮全局识别极易低估主食净碳水；针对泡发干货（紫菜、木耳、虾皮）与高水分凝胶小吃（冰粉、凉粉、魔芋），也需区分复水状态与干重密度的量级差异。
2. **中餐营养成分的本土化准确匹配**：通用英文食品库在跨语言检索中易引入偏差，软件以《中国食物成分表》本土标准数据作为优先基准，并叠加生物学极值纠偏与烹饪方式修正，保证中餐熟重计算贴合实际营养构成。
3. **贴合临床“211 餐盘法”的结构化调节与补充**：精制主食、非淀粉蔬菜与优质蛋白对餐后血糖的影响差异显著。系统支持按 **主食 / 蔬菜 / 荤菜** 三类独立调整摄入比例，并支持对未入镜或漏拍的主食（米饭、面条、馒头等）进行多行精细补充与预设换算。
4. **生理变异适配与免指尖血闭环校准**：依据个体血糖反应差异（Zeevi 2015 PPGR 变异性）及临时生理状态（生病/发热、高压力/焦虑、熬夜/缺觉、刚运动完、生理期/孕期、饮酒、使用激素药），静态统一公式难以长期精准。系统允许无创点选餐后 4~6 小时体感状态（偏低 / 平稳 / 偏高）并结合实际注射剂量与可选指尖血测值，通过温和 EMA 渐进收敛个人敏感度 $k_{\text{user}}$ 与有效碳水比（ICR）。
5. **多维趋势复盘与去标识化咨询**：支持日/周/月回溯分析与自然日历检索，聚焦碳水分配与 GI 饮食结构；并在外部 AI 健康咨询前完成端侧个人身份信息（PII）脱敏。

### 1.2 目标用户与产品价值
* **目标人群**：1 型糖尿病、2 型糖尿病、妊娠期糖尿病患者，以及需监测餐后血糖波动的糖前期或体重管理人群。
* **核心价值**：免标尺两阶段视觉精算、本土营养校验与异常纠偏、“211 三类分量调节 + 额外主食补充”、生理状态联动胰岛素参考带、ΔG 置信区间模拟与 WorkManager 4~6 小时体感闭环自校准，以及本地脱敏 GI 智能顾问。

---

## 二、 功能模块定义

### 2.1 首次引导与冷启动建档
* **实现位置**：[AuthOnboardingScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/AuthOnboardingScreen.kt)
* **功能说明**：提供四阶段初始化引导流程（欢迎引导、核心能力概览、医疗免责确认、个人生理建档），支持离线单用户即时初始化。档案包含糖尿病分型、常规胰岛素剂型及剂量范围、身高、体重与年龄，并依据临床规则冷启动初始个人敏感度 $k_{\text{user}}$。

### 2.2 首页代谢概览
* **实现位置**：[HomeScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/HomeScreen.kt)
* **功能说明**：
  * **状态徽章与动态配额圆环**：依据当日及近期代谢情况呈现评估状态与当日净碳水消耗占比及剩余预算。
  * **基础代谢与 7 日平稳度卡片**：实时展示预估总热量、膳食纤维与近 7 日达标平稳度趋势。
  * **快捷入口与今日餐盘便当格子**：直达“拍餐盘测糖”“问 GI 助手”“统计看板”，并在底部以高质感定制插画卡片展示当日餐食记录与峰值预览。

### 2.3 多图采集与两阶段粒子加载体验
* **实现位置**：[CameraCaptureScreen.kt](app/src/main/java/com/example/diabetesassistant/camera/CameraCaptureScreen.kt)、[RecognitionLoadingScreen.kt](app/src/main/java/com/example/diabetesassistant/camera/RecognitionLoadingScreen.kt)、[BoidsLoadingOverlay.kt](app/src/main/java/com/example/diabetesassistant/ui/components/BoidsLoadingOverlay.kt)
* **功能说明**：
  * **多图暂存台**：无需硬币参照物，直接调用系统相机或相册多选，单次最多支持导入 **6 张**同餐影像，配合专属引导插画，支持网格预览与单张管理。
  * **Boids 群鸟粒子阶段可视化**：分析加载期通过基于 `Canvas` 的 Boids 仿真粒子群动态反馈分析进程，随两阶段管道在 **Stage 1 全图容器定位与裁切**（`STAGE_1_DETECT_AND_CROP`）与 **Stage 2 局部精算与代谢模拟**（`STAGE_2_ESTIMATE_AND_PREDICT`）间平滑过渡。

### 2.4 七层结构餐盘详情与闭环校准工作台
* **实现位置**：[ArchiveDetailScreen.kt](app/src/main/java/com/example/diabetesassistant/camera/ArchiveDetailScreen.kt)、[CameraRecognitionViewModel.kt](app/src/main/java/com/example/diabetesassistant/camera/CameraRecognitionViewModel.kt)
* **功能说明**：
  * **Layer 1~2 识别明细与“211”三类滑块调节**：按主食置顶排序展示各菜品卡片及三分类无边框标签（主食 / 素 / 荤）；提供主食、蔬菜、荤菜三个独立滑块与快捷百分比预设，任意参数修改经 `250ms` 防抖触发实时重算。
  * **Layer 3 可展开多行主食补充卡**：未检出或漏算主食时可展开添加多行主食，内置 8 类主食（米饭、面条、馒头等）上弹选种格与碗/个快捷份量换算，同步计入总碳水、加权 GI 与档案柱状图统计。
  * **Layer 4~5 ΔG 置信曲线与生理状态多选**：采用自研 [DeltaGConfidenceChart.kt](app/src/main/java/com/example/diabetesassistant/ui/components/DeltaGConfidenceChart.kt) 绘制 0~240 分钟血糖增量曲线与 `HIGH / MEDIUM / LOW` 动态半宽置信阴影带（`±10% / ±15% / ±25%`），支持横向拖拽查看任意分钟数值；支持选填餐前血糖与 7 项生理状态标签多选。
  * **Layer 6 个人胰岛素参考区间色带**：支持 [SpringSegmentedCapsule.kt](app/src/main/java/com/example/diabetesassistant/ui/components/SpringSegmentedCapsule.kt) 弹簧胶囊切换 **速效 / 短效 / 中效 / 长效** 与注射时机偏好；随个人 `carbRatioFactor` 与当前生理状态系数动态换算有效碳水比及**参考基线**，在彩虹平滑渐变条带上以**白色圆点**标记推荐基线、**黑色胶囊标签**标记本餐实际注射剂量。
  * **Layer 7 餐后 4~6 小时体感校准闭环**：餐食保存后通过 [PostMealCheckWorker.kt](app/src/main/java/com/example/diabetesassistant/notification/PostMealCheckWorker.kt) 与 [PostMealFeedbackReceiver.kt](app/src/main/java/com/example/diabetesassistant/notification/PostMealFeedbackReceiver.kt) 调度 4 小时后的通知回访；用户亦可在详情页直接点选 `偏低 / 平稳 / 偏高` 并选填实测血糖。单餐锁定校准前锚定基线（`calibrationBaseKUser`、`calibrationBaseCarbRatioFactor`），支持同一餐内修改剂量或重新选择状态而绝不重复叠加。

### 2.5 多维代谢分析看板与自然日历回溯
* **实现位置**：[ArchiveScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/ArchiveScreen.kt)
* **功能说明**：
  * **日 / 周 / 月三态视图与快捷时间轴**：日视图顶部提供近 7 天快捷胶囊条与自研日历弹窗（支持点击年份、月份展开独立子选择网格及一键“回到今天”）；周视图与月视图支持以所选日期为窗口末日向上回看历史周期。
  * **Fitonist 风格分段胶囊柱状图**：日看板（上午/下午/晚上，按主食/蔬菜/荤菜三段胶囊堆叠，完整纳入手动补充主食）与周看板（7 天按早/午/晚三时段胶囊堆叠）统一采用粗圆角分离胶囊样式：**默认全部柱条高饱和点亮**并展示段内克重角标；点击任意柱条或 X 轴标签即刻切换为单柱高亮聚焦、其余柱条转为斜纹降噪对比，并在上方卡片呈现精细分组明细（无遮挡悬浮窗），再次点击即可恢复全选。
  * **GI 饮食结构分布环与流水记录**：采用 `StrokeCap.Round` 分段独立圆弧展示低/中/高 GI 分布占比，并按日/周/月流水展示餐食历史记录与删除二次确认。

### 2.6 GI 专属健康顾问（AI 问答）与个人中心
* **实现位置**：[AiAssistantScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/AiAssistantScreen.kt)、[LifeScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/LifeScreen.kt)
* **功能说明**：
  * **端侧脱敏与快捷提示卡**：[PrivacyDataMasker.kt](app/src/main/java/com/example/diabetesassistant/domain/privacy/PrivacyDataMasker.kt) 自动剥离 PII，仅提取脱敏的分型、敏感度 $k_{\text{user}}$、有效 ICR、校准次数与近期餐饮趋势上下文；支持流式 Markdown、深度思考（`deepseek-reasoner`）思维链折叠与临床指南检索来源标注。
  * **个人中心**：展示个人代谢指纹（分型、实时 $k_{\text{user}}$、参考 ICR、BMI、已闭环校准次数与默认注射时机偏好），提供四级医学碳水配额滑块、三态深浅主题切换及本地数据重置。

---

## 三、 核心计算流程与数学模型

测算主流程由 [AnalyzeFoodUseCase.kt](app/src/main/java/com/example/diabetesassistant/domain/usecase/AnalyzeFoodUseCase.kt) 与 [GlucosePredictionEngine.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/GlucosePredictionEngine.kt) 协同执行，全链路在端侧完成：

```mermaid
flowchart TD
    A["多图采集 (1~6 张餐盘影像)"] --> B["Stage 1: DeepSeek-flash 定位分区\n识别独立容器 box_2d、区分主碗与续面副碗"]
    B --> C["BitmapCropper 端侧高清晰裁切"]
    C --> D["Stage 2: 聚焦精算与 JSON 净化\n输出主食净碳水、脂肪/蛋白与估重置信度"]
    D --> E["三级碳水核验\n本土熟食成分表优先 -> USDA 缓存纠偏 -> 烹饪修正"]
    E --> F["211 三元组分 + 补充主食汇总\n主食 / 蔬菜 / 荤菜线性守恒 + 动态加权 GI"]
    F --> G["ΔG Gamma 动力学模拟\n纳入时间权重、脂肪蛋白延迟、生理标签与实注阻尼"]
    F --> H["生理状态联动胰岛素参考色带\n有效 ICR = 12 * factor / stressFactor"]
    G --> I["WorkManager 4h 回访 + 双闭环 EMA 反推\n更新个人 k_user 与 carbRatioFactor"]
```

### 3.1 两阶段 Detect-then-Estimate 与中餐纠偏防线
1. **Stage 1 容器定位与多碗分离**：针对多碗并置场景要求分别框出 `box_2d`，显式区分大深汤碗（`17~22cm`）与独立 `加面 / 续粉 / 米饭` 副碗，借助筷子（`~22cm`）与汤勺头（`~4cm`）建立隐式尺度参照，并调用 `BitmapCropper` 裁切局部大图。
2. **Stage 2 主食防低估与本土库优先级**：内置 **200+** 条目本土成分库（[BuiltInCarbFallback.kt](app/src/main/java/com/example/diabetesassistant/data/local/BuiltInCarbFallback.kt)），涵盖汤粉面类熟重（`细米粉 / 螺蛳粉 / 续面` 等）、高水分凝胶（`冰粉 1.5g/100g`、`凉粉 9.2g/100g`、`魔芋 2.2g/100g`）与泡发干货干重当量；在代码层通过 `.sanitized()` 净化 Gson 反序列化缺失字段，防止局部 JSON 触发非空参数异常。

### 3.2 个体化 ΔG 动力学与双闭环自校准模型
核心算法见 [AlgorithmConstants.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/AlgorithmConstants.kt)、[GlucosePredictionEngine.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/GlucosePredictionEngine.kt) 与 [InsulinBandCalculator.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/InsulinBandCalculator.kt)：

```text
1. 有效血糖负荷与峰值达峰时刻:
   w_other     = clamp(0.55 - 0.005 * fat_g - 0.004 * protein_g, 0.30, 0.60)
   GL_eff      = stapleCarbs * 1.0 + otherCarbs * w_other
   t_peak(min) = clamp(85 - 35 * (GI / 100) + 0.35 * fat_g + 0.15 * protein_g, 40, 140)
   alpha       = clamp(3.0 - 1.3 * (GI / 100), 1.3, 3.0)

2. 生理状态、黎明现象与外源胰岛素阻尼:
   w_time      = { 1.15 (05:00~10:30), 1.00 (10:30~16:30), 1.05 (其余时段) }
   w_stress    = clamp(乘积(所选生理状态倍率), 0.65, 1.85)
   ICR_eff     = clamp((12 * carbRatioFactor) / w_stress, 3.0, 36.0)
   damping     = clamp(1.12 - 0.32 * (D_actual / (totalCarbs / ICR_eff)), 0.55, 1.15) (若填写实注剂量)
   ΔG_peak     = GL_eff * (GI / 100) * 0.05 * k_user * w_time * w_stress * damping
   ΔG(t)       = ΔG_peak * (t / t_peak)^alpha * exp(alpha * (1 - t / t_peak))

3. 生理联动三段胰岛素参考色带:
   baseIU      = clamp(totalCarbs / ICR_eff, minIU, maxIU)
   蓝 / 绿 / 红界线按 [minIU, 0.7 * baseIU], [0.7 * baseIU, 1.3 * baseIU], [1.3 * baseIU, maxIU] 动态延展

4. 双闭环 EMA 反推校准 (η = 0.20, 单步倍率钳位 [0.82, 1.18]):
   - 静息反算: D_resting = D_actual / w_stress
   - 支持三条收敛路径:
     A) 有实测餐后血糖 -> ΔG_actual / ΔG_peak 比例 EMA 更新 k_user 与 carbRatioFactor
     B) 无指尖血但有 D_actual + 体感(低/稳/高) -> 区分过量追加与常规偏高，反向更新静息 ICR 与 k_user
     C) 仅点选体感 -> 保守步长渐进微调 (k_user ∈ [0.30, 3.50], carbRatioFactor ∈ [0.25, 3.00])
```

---

## 四、 视觉传达与设计系统

系统基于 Material 3 与自研视觉 Token 体系构建，支持浅色（临床柔和淡彩）与深色（深夜低眩光 OLED 适配）双模切换：

* **色彩与表面层次**：由 [Theme.kt](app/src/main/java/com/example/diabetesassistant/ui/theme/Theme.kt)、[HealthPalette.kt](app/src/main/java/com/example/diabetesassistant/ui/theme/HealthPalette.kt) 与 [Type.kt](app/src/main/java/com/example/diabetesassistant/ui/theme/Type.kt) 管理语义色彩与等宽数字（`tabular`）；主色浅色 `#227B4E` / 深色 `#4CAF7A`，搭配 [AmbientGlowBackground.kt](app/src/main/java/com/example/diabetesassistant/ui/components/AmbientGlowBackground.kt) 环境光晕与基于 `Haze` 的 [GlassCard.kt](app/src/main/java/com/example/diabetesassistant/ui/components/GlassCard.kt) 无冗余边框层叠容器。
* **图标与定制插画统一**：全项目统一采用 `Lucide Icons` 线性扁平图标规范，并在 `res/drawable-nodpi/` 引入 `illu_capture_hero.png` 与 `illu_empty_plate.png` 高质感医疗饮食插画，取代空状态纯文字占位。
* **自适应粘连悬浮导航**：在 [GooeyFloatingMenu.kt](app/src/main/java/com/example/diabetesassistant/ui/components/GooeyFloatingMenu.kt) 与 [DiabetesAssistantApp.kt](app/src/main/java/com/example/diabetesassistant/DiabetesAssistantApp.kt) 中，底栏通过弹簧形变与右上角拍照快捷圆钮保持轻盈呼吸感，进入二级拍照、加载、详情或对话页面时自动隐退。

---

## 五、 技术栈与工程结构

### 5.1 核心技术栈
* **基础环境**：Kotlin `2.0.21` · Android Gradle Plugin `9.0.1` · `minSdk 34` / `compileSdk 36` / `targetSdk 36` · JVM 17
* **UI 与交互动效**：Jetpack Compose (`Compose BOM 2024.09.00`) · Material 3 · Navigation Compose `2.8.3` · `Haze 1.7.1` · `Composables Core 1.11.2` · `Icons Lucide Android 2.2.1`
* **架构与持久化**：MVVM + Clean Architecture · Hilt `2.57.1` (KSP `2.0.21-1.0.28`) · Room `2.7.2`（Schema **`v7`**，含 `MIGRATION_1_2` 至 `MIGRATION_6_7` 无损迁移）· DataStore Preferences `1.1.1` · WorkManager `2.10.1`
* **网络与多媒体**：Retrofit `2.11.0` + OkHttp `4.12.0` + Gson `2.10.1` · CameraX `1.4.0` · Coil Compose `2.7.0`

### 5.2 代码目录结构

```text
app/src/main/java/com/example/diabetesassistant/
├── camera/                   # 多图暂存、端侧裁切(BitmapCropper)、加载与七层代谢复盘详情页
├── data/
│   ├── local/                # Room 数据库(v7 Schema)、BuiltInCarbFallback 成分表、DataStore
│   ├── model/                # DishRecognitionResult (含安全净化与三分类)、血糖与胰岛素参数模型
│   ├── remote/               # DeepSeek/USDA API 定义、ApiKeyProvider、OkHttp 重试拦截器
│   └── repository/           # AI 流式对话与视觉解析仓库、营养核验仓库、本地档案与用户仓库
├── di/                       # Hilt 全局依赖注入模块 (AppModule)
├── domain/
│   ├── algorithm/            # 碳水与 GI 计算、ΔG Gamma 动力学与 EMA 校准引擎、生理联动胰岛素色带
│   ├── privacy/              # 本地健康信息 PII 脱敏器
│   ├── search/               # 临床指南匹配与公开医学摘要检索
│   └── usecase/              # 两阶段餐食分析主用例及各业务子用例
├── navigation/               # 路由定义与页面导航图
├── notification/             # WorkManager 餐后 4~6h 延迟通知调度与快捷反馈接收器
└── ui/
    ├── components/           # Boids 粒子动画、ΔG 置信曲线、粘连底栏、弹簧分段胶囊、毛玻璃容器
    ├── screens/              # 引导页、首页、Fitonist/日历看板页、AI 助手页、个人中心页
    └── theme/                # 双模色板定义、主题管理、Tabular 字体排版
```

### 5.3 本地构建与测试

1. **配置环境变量**：在项目根目录 `local.properties`（已配置于 `.gitignore`）中填写 Android SDK 路径及 API Key：
   ```properties
   sdk.dir=YOUR_ANDROID_SDK_PATH
   DEEPSEEK_API_KEY=your_deepseek_api_key
   USDA_API_KEY=your_usda_fdc_api_key
   ```
2. **执行单元测试**（覆盖两阶段 Prompt 约束、Gson 缺省净化、碳水/补充主食守恒、ΔG 动力学与 EMA 闭环校准、生理联动胰岛素色带、本土成分库、隐私脱敏、时间戳固化等 **11 个测试套件共 97 项单元测试**）：
   ```powershell
   .\gradlew testDebugUnitTest
   ```
3. **编译并安装 Debug 包**：
   ```powershell
   .\gradlew assembleDebug
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```

---

## 六、 医疗免责声明

本软件提供的营养成分估算、血糖动力学增量模拟曲线、胰岛素参考剂量区间及 AI 健康顾问解答，均基于公开营养学数据库、数学模型与临床诊疗指南整理，**仅用于日常饮食记录与自我健康管理参考，不构成任何临床诊断或处方依据**。实际胰岛素注射剂量调整及急症处置，请务必严格遵从执业医师的临床指导。
