# 糖控助手 (GI-Checker) —— 产品规格、算法引擎与系统架构白皮书

> 一款基于 **两阶段多模态视觉识别（Detect-then-Estimate）**、**个体化餐后血糖动力学建模（ΔG Kinetics）** 与 **免指尖血双闭环 EMA 自校准** 的 Android 糖尿病饮食评估与代谢辅助管理应用（包名：`com.example.diabetesassistant`）。

本文档面向 **产品经理（临床需求、用户体验、商业与合规边界）** 与 **软件工程师（Clean Architecture、算法数学模型、多层次纠偏闭环与工程稳定性）** 双重视角编写，系统阐述 GI-Checker 从餐盘影像识别到个体敏感度长期演进的完整设计。

---

## 目录

- [一、 产品经理视角：临床痛点、用户价值与体验设计](#一-产品经理视角临床痛点用户价值与体验设计)
- [二、 软件工程师视角：系统架构、技术选型与关键工程决策](#二-软件工程师视角系统架构技术选型与关键工程决策)
- [三、 全流程架构与核心功能模块](#三-全流程架构与核心功能模块)
- [四、 核心算法详述：视觉精算与血糖增量动力学](#四-核心算法详述视觉精算与血糖增量动力学)
- [五、 纠偏与自校准机制全解析](#五-纠偏与自校准机制全解析)
- [六、 视觉系统与微交互规范](#六-视觉系统与微交互规范)
- [七、 工程目录、测试矩阵与本地构建](#七-工程目录测试矩阵与本地构建)
- [八、 医疗合规与免责声明](#八-医疗合规与免责声明)

---

## 一、 产品经理视角：临床痛点、用户价值与体验设计

### 1.1 临床需求洞察与五大产品痛点
在糖尿病医学营养治疗（MNT）的实际生活场景中，糖友日常控糖往往受困于以下五个典型断点：

| 痛点维度 | 传统工具 / 单轮 AI 方案局限 | GI-Checker 产品解法 |
| :--- | :--- | :--- |
| **1. 中餐非标容器与遮挡陷阱** | 单轮全局看图对中餐汤粉面（如螺蛳粉、牛肉面表层被红油与炸腐竹遮盖）极易大幅低估碗底主食；“主碗 + 加粉/续面副碗”常被合并漏算；泡发干货（紫菜、木耳）或高水凝胶（冰粉、凉粉）常被当成高碳水干品。 | **两阶段 Detect-then-Estimate + 隐式餐具尺度锚定**：Stage 1 强制拆分多个碗盘与副碗，端侧 `BitmapCropper` 裁切大图后，Stage 2 结合深汤碗/饭碗/筷子体积先验精算，重点防主食低估与水合密度误判。 |
| **2. 西方食品库跨语言幻觉** | 直接查英文营养库（USDA）容易将中餐“鸡蛋”匹配为“鸡蛋挂面”（碳水 57g+）、将“冰粉”匹配为“生玉米淀粉”（85g+），数值失真严重。 | **《中国食物成分表》优先 + 生物极值拦截**：Built-in 200+ 条目本土熟食成分库优先命中；对外部库与缓存强制执行生物学上限过滤，彻底隔离脏数据。 |
| **3. 静态整餐比例与真实进食脱节** | 临床倡导“211 餐盘法”（2 份非淀粉蔬菜 + 1 份蛋白 + 1 份主食），用户常“菜肉吃完、主食只吃一半”或额外加一碗饭；简单对总餐食乘以同一百分比会把高碳水主食和低碳水蔬菜等比例缩小。 | **211 三元组分独立滑块 + 可扩展主食补充器**：主食、蔬菜、荤菜各自独立调节比例；支持未入镜主食（米饭/面条/米粉/馒头等 8 类）按碗/个预设补充，并全量闭环参与净碳水、加权 GI、ΔG 与档案图表计算。 |
| **4. 个体代谢差异与“采血疲劳”** | 相同饮食在不同人的餐后血糖反应（PPGR）差异极大（Zeevi et al., 2015）；发烧、高压、熬夜或运动后胰岛素敏感度也会剧烈波动；同时多数用户无法坚持每餐刺破指尖测餐后血糖，导致模型无法演化。 | **生理标签瞬时调节 + 4.5h 无创体感双闭环**：提供 7 项临床生理标签即时调制曲线峰值与胰岛素参考区间；通过 `WorkManager` 餐后 4.5 小时通知一键回访“偏低 / 平稳 / 偏高”，结合实注剂量与可选血糖实现 EMA 渐进式个体化校准。 |
| **5. 医疗信息高压与隐私敏感** | 冰冷的超标报警易引发糖尿病心理痛苦（Diabetes Distress）；病型、用药与体型等敏感健康数据上传云端存在合规风险。 | **轻量增量语言 + 100% 本地闭环脱敏**：所有建档、档案流水、计算与算法参数全部本地 Room 持久化；AI 顾问请求前自动经 `PrivacyDataMasker` 剥离全部个人身份信息（PII），仅传递匿名趋势。 |

### 1.2 目标用户与核心用户旅程（User Journey）
* **目标人群**：1 型糖尿病（强依赖碳水比 ICR 与餐前大剂量估算）、2 型糖尿病（关注餐后峰值削峰与 211 饮食结构）、妊娠期糖尿病（精细控制餐后高血糖）、减脂与控糖先遣人群。
* **完整体验闭环**：
  ```text
  [1. 四步冷启动建档] 录入分型/胰岛素类型/体重/年龄 -> 冷启动初始个人敏感度 k_user
         ↓
  [2. 多图无标尺采集] 免硬币多角度拍餐盘（至多 6 张） -> Boids 粒子动画反馈两阶段进程
         ↓
  [3. 七层复盘工作台] 核对菜品明细 -> 补充遗漏主食 -> 调 211 滑块 -> 勾选生理标签与餐前糖
         ↓             （任意调节 <2ms 本地瞬时联动 ΔG 置信带曲线与胰岛素彩虹参考色带）
  [4. 自动建档与调度] 锁定原始用餐时间 recordDate 存入 Room -> 自动预约 270 分钟后回访提醒
         ↓
  [5. 双闭环自校准]   餐后 4–6h 通知栏轻触「偏低/平稳/偏高」（或详情页填实测糖/实注剂量）
         ↓             -> EMA 渐进更新个人 k_user 与 carbRatioFactor -> 下一餐模型更贴近本人体质
  [6. 看板复盘与问答] 日/周/月 Fitonist 看板 + 年月日历回看 -> 脱敏上下文唤起 AI 临床指南助手
  ```

---

## 二、 软件工程师视角：系统架构、技术选型与关键工程决策

### 2.1 分层架构设计（MVVM + Clean Architecture）
项目严格遵循单向数据流（UDF）与关注点分离原则，领域算法层纯 Kotlin 实现，不依赖 Android Framework，保障高度可测性与计算确定性：

```mermaid
flowchart TD
    UI["Presentation Layer (Jetpack Compose / M3 / Canvas)"] --> VM["ViewModel Layer (StateFlow / Coroutines / 250ms Debounce)"]
    VM --> UC["Domain UseCase Layer (AnalyzeFoodUseCase / CalculateInsulinBandUseCase)"]
    UC --> ALG["Pure Kotlin Algorithm Engine (GlucosePredictionEngine / CarbAndGiCalculator / InsulinBandCalculator / FocusPeriodAnalyzer)"]
    UC --> PRIV["Privacy & Evidence (PrivacyDataMasker / MedicalSearchProvider)"]
    UC --> REPO["Data Repository Layer (AiRepository / NutritionRepository / FoodRecordRepository / UserRepository)"]
    REPO --> LOCAL["Local Persistence (Room v7 / DataStore / BitmapCropper)"]
    REPO --> REMOTE["Remote APIs (DeepSeek Flash-Chat-Reasoner / USDA FDC)"]
    VM --> WM["Background Loop (WorkManager 270min Check / BroadcastReceiver)"]
    WM --> REPO
    WM --> ALG
```

### 2.2 核心技术栈与版本矩阵
| 层级 | 技术组件 | 精确版本 / 配置 |
| :--- | :--- | :--- |
| **语言与编译** | Kotlin · Android Gradle Plugin · JVM | Kotlin `2.0.21` · AGP `9.0.1` · KSP `2.0.21-1.0.28` · JVM `17` |
| **系统兼容** | Android SDK | `minSdk 34` / `compileSdk 36` / `targetSdk 36` |
| **UI 与动效** | Jetpack Compose · Material 3 · Haze · Lucide | Compose BOM `2024.09.00` · Navigation `2.8.3` · `Haze 1.7.1` · `Lucide Icons 2.2.1` |
| **依赖注入与异步** | Hilt · Coroutines · WorkManager | Hilt `2.57.1` · WorkManager `2.10.1` |
| **本地持久化** | Room · DataStore Preferences | Room `2.7.2`（Schema **`v7`**，`MIGRATION_1_2` 至 `MIGRATION_6_7`）· DataStore `1.1.1` |
| **网络与影像** | Retrofit · OkHttp · Gson · CameraX · Coil | Retrofit `2.11.0` · OkHttp `4.12.0` · Gson `2.10.1` · CameraX `1.4.0` · Coil `2.7.0` |

### 2.3 关键架构决策记录（ADR Highlights）
1. **为什么采用“交互重算与 AI 文案生成解耦”设计？**
   * **工程问题**：早期版本在详情页滑动 211 滑块时，每次防抖（`250ms`）重算都会同步调用 DeepSeek 接口重新生成餐后文本建议，导致用户快速拖动时产生明显的网络等待与任务取消延迟感。
   * **决策**：为 `AnalyzeFoodUseCase.analyzeParsedResult` 引入 `fetchAiReminders: Boolean` 参数；首轮识别（`invoke`）获取完整建议，所有交互重算（`recalculate`）设为 `false`，保持纯本地确定性计算（耗时 `< 2ms`），并配合 `FocusPeriodAnalyzer` 本地兜底文案无缝覆盖异常场景。
2. **为什么自研 `Canvas` 图表（`DeltaGConfidenceChart` / `ArchiveScreen`）而非全面复用第三方图表库？**
   * Vico 等通用图表库较难丝滑支持“不规则半透明置信阴影包络带 `[deltaGLower, deltaGUpper]` + 手势拖拽 Scrub 瞬时胶囊 + Fitonist 斜纹降噪对比柱 + 独立无灰轨圆角分段环”。纯 Compose `Canvas` 配合 `graphics.nativeCanvas` 实现了零额外渲染开销的高定视觉。
3. **为什么通过 `DishRecognitionResult.sanitized()` 主动防御 Gson 空安全陷阱？**
   * **根因**：Kotlin data class 声明的默认非空参数（如 `val ingredients: List<Ingredient> = emptyList()`）在 Gson 通过 `sun.misc.Unsafe` 反序列化缺少该键的 JSON（如 Stage 1 仅返回定位框）时会被置为 **运行时 `null`**；后续一旦调用 `.copy(...)`，Kotlin 字节码的 `checkNotNullParameter` 会直接抛出 `NullPointerException`。
   * **方案**：在模型反序列化出口（Stage 1/2/Fallback 解析与 `loadRecord`）全面强制调用构造器级 `.sanitized()` 净化，彻底杜绝运行期隐藏空指针。
4. **为什么选用 `WorkManager`（270 分钟延时唯一任务）而非精确闹钟调度餐后回访？**
   * 血糖校准非秒级强定时急救任务，遵循 `WorkManager` (`ExistingWorkPolicy.REPLACE`, unique work key `"post_meal_check_$recordId"`) 既避免 Android 14+ 对 `SCHEDULE_EXACT_ALARM` 的高权限侵扰，又保证进程重启后任务持久不丢。

---

## 三、 全流程架构与核心功能模块

### 3.1 七层结构餐盘详情工作台（[ArchiveDetailScreen.kt](app/src/main/java/com/example/diabetesassistant/camera/ArchiveDetailScreen.kt)）
按临床信息阅读权重由上至下构建 7 个逻辑层，兼顾信息密度与操作直觉：
1. **Top Header & 结论概览条**：顶部直接呈现随生理/敏感度动态换算后的实时 **碳水比胶囊（1:x.x）**，下方汇总卡片突出展示 **本餐实际摄入净碳水** 与 **加权 GI** 及估重置信度徽标。
2. **Layer 1–2 菜品拆解卡（STAPLE 置顶排序）**：每道菜显示端侧裁切局部图、无边框三类填充标签、容器体积说明以及内部流式食材微标签。
3. **Layer 3 可展开多行主食补充卡**：内置 `StapleKind`（米饭 28.6g、面条 24.7g、米粉 25.0g、馒头 47.0g、包子 30.0g、粥品 9.8g、薯类 20.1g、杂粮饭 23.5g）及碗/个快捷换算；未满 100% 时实时展示按主食比例折算后的实际摄入碳水，异步重载档案自动回显克重。
4. **Layer 4 超薄 211 份量调节抽屉**：独立调节 **主食 / 蔬菜 / 荤菜** 摄入比例，防抖 `250ms` 联动全部指标。
5. **Layer 5 ΔG 血糖增量曲线与生理状态多选**：`DeltaGConfidenceChart` 支持左右拖拽读取 0–239 分钟增量及叠加餐前血糖后的参考绝对值；下方提供 7 项生理标签多选与 `FocusPeriodRow` 风险时段提醒。
6. **Layer 6 个人胰岛素参考区间条带**：支持 `SpringSegmentedCapsule` 弹簧胶囊切换 **速效 / 短效 / 中效 / 长效** 及 **餐前注射 / 餐后追加** 时机偏好（自动持久化至 DataStore）；彩虹渐变条带同步绘制 **白色推荐基线圆点** 与 **黑色实际注射剂量标尺**。
7. **Layer 7 餐后 4–6 小时校准卡**：按严格临床排序展示 **`偏低` / `平稳` / `偏高`**，选填实测餐后血糖，点击即刻触发双闭环 EMA 校准并返回可读性摘要。

### 3.2 多维代谢分析看板与自然日历（[ArchiveScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/ArchiveScreen.kt)）
* **7 天快捷日期条 + 自研年/月/日日历弹窗**：日视图顶部配备最近 7 天横向胶囊条，点按“日历”可展开独立日历模态框，支持点击年份展开年份选择网格、点击月份展开 12 月快捷网格以及“回到今天”。
* **跨周期锚定日期回看**：日看板选中的日期 `selectedDate` 常驻保留，切换至 **周看板（近 7 日窗口）** 或 **月看板（近 30 日窗口）** 时以该日期作为窗口最后一天向前回溯，无需重新翻找。
* **Fitonist 风格分段胶囊柱状图**：
  * 日看板（上午 0–10h / 下午 11–17h / 晚上 18–24h，内部按 **主食 / 蔬菜 / 荤菜** 分段）与周看板（7 天，按 **早 / 午 / 晚** 分段）共享同一套粗圆角分离胶囊绘图引擎。
  * **全亮默认 + 点按聚焦机制**：默认未选中具体某列时（`null`），所有非零柱条全彩高饱和点亮并在胶囊内展示克重；点按任一柱条或 X 轴标签聚焦该柱，其余柱条自动转为浅灰斜纹降噪对比，并在摘要区展示精确拆分（再次点按或点右上角胶囊恢复全选，无遮挡气泡弹窗）。
* **GI 饮食结构分布环与流水**：`108.dp` 分段独立圆弧（`StrokeCap.Round`，零灰底轨道）展示低/中/高 GI 比例与餐次总数，底部按真实锁定时间 `recordDate` 倒序呈现历史记录。

### 3.3 其他支撑模块
* **首页与个人中心**（[HomeScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/HomeScreen.kt)、[LifeScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/LifeScreen.kt)）：展示代谢指纹（个人实时 $k_{\text{user}}$、有效 ICR、BMI、累计校准次数）、每日配额四档 presets（`130g 严格` / `160g 稳健` / `210g 适度` / `260g 日常`，滑块范围 `50g–300g`）、主题外观切换与安全重置。
* **GI 智能顾问**（[AiAssistantScreen.kt](app/src/main/java/com/example/diabetesassistant/ui/screens/AiAssistantScreen.kt)、[PrivacyDataMasker.kt](app/src/main/java/com/example/diabetesassistant/domain/privacy/PrivacyDataMasker.kt)、[MedicalSearchProvider.kt](app/src/main/java/com/example/diabetesassistant/domain/search/MedicalSearchProvider.kt)）：端侧剥离姓名/ID/头像后组装脱敏代谢上下文，结合本地《中国2型糖尿病防治指南》/《ADA 临床标准》及轻量公开网络摘要，支持 DeepSeek `deepseek-chat` 常规问答与 `deepseek-reasoner` 思维链折叠流式渲染。

---

## 四、 核心算法详述：视觉精算与血糖增量动力学

系统测算核心由 [AnalyzeFoodUseCase.kt](app/src/main/java/com/example/diabetesassistant/domain/usecase/AnalyzeFoodUseCase.kt)、[CarbAndGiCalculator.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/CarbAndGiCalculator.kt)、[GlucosePredictionEngine.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/GlucosePredictionEngine.kt) 与 [InsulinBandCalculator.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/InsulinBandCalculator.kt) 联合构成。

### 4.1 两阶段 Detect-then-Estimate 视觉解析管线
* **Stage 1（容器定位与坐标输出）**：提示词 `STAGE1_DETECT_PROMPT` 规定以常规饭碗/加粉小碗（11–13cm）、店售深汤碗（17–22cm）、筷子（约 22cm）及汤勺头（约 4cm）作为隐式尺度锚点，并**强制将主碗与旁侧独立“续面/加粉/米饭小碗”拆分成多条记录**，输出归一化坐标 `box_2d: [ymin, xmin, ymax, xmax]`（支持 0–1 与 0–1000 自动归一）。
* **端侧高清晰裁切**：`BitmapCropper` 读取原图并处理 EXIF 旋转角度，依据 `BoundingBox` 按上下左右各外扩 `marginRatio = 0.06f` 安全边界裁切高清晰度局部图落盘（同时过滤面积占比低于 `2.5%` 的极微碎片框），作为 Stage 2 输入与详情页缩略图。
* **Stage 2（聚焦精算与兜底）**：`buildStage2EstimatePrompt` 带入容器描述与分类上下文，针对被红油/浇头覆盖的汤粉面强化体积极值约束（餐饮大汤碗熟粉/面 net weight 参照 `250–400g`、加粉副碗参照 `150–240g`），直出 `carbs_g`、`fat_g`、`protein_g`、`gi_value` 及 `confidence`。若 Stage 1/2 任一环节解析异常，平滑降级至单轮全图兜底提示词 `FOOD_ANALYSIS_PROMPT`。

### 4.2 211 三元组分计算与加权 GI 模型
1. **食材净碳水计算**：
   $$\mathrm{CombinedCarbs}_{100g} = \max(0,\ \mathrm{BaseCarbs}_{100g} + \mathrm{CookingCorrection}_{100g})$$
   若模型 Stage 2 直出有效 `carbs_g` 且通过防爆碳校验，则优先采用直出碳水，否则按 $\mathrm{CombinedCarbs}_{100g} \times \mathrm{Weight}_g / 100$ 结算。
2. **烹饪方式修正值**（Room 表 `cooking_method_table`）：
   | 烹饪方式 | `蒸` / `煮` / `白灼` | `凉拌` / `煲汤` | `炒` / `烤` / `烧烤` | `爆炒` / `干煸` | `红烧` | `油炸` | `糖醋` |
   | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
   | **碳水修正 (g/100g)** | `0` | `+1` | `+2` | `+3` | `+5` | `+6` | `+8` |
3. **211 线性质量守恒与动态加权 GI**（包含按主食比例同步缩放的手动补充主食，默认按精制主食 `GI = 72` 参与加权）：
   $$\mathrm{StapleTotal} = \left(\sum_{i \in \mathrm{Staple}} C_i + C_{\mathrm{manual}}\right) \cdot I_{\mathrm{staple}}$$
   $$\mathrm{OtherTotal} = \left(\sum_{j \in \mathrm{Veg}} C_j\right) \cdot I_{\mathrm{veg}} + \left(\sum_{k \in \mathrm{Meat}} C_k\right) \cdot I_{\mathrm{meat}}$$
   $$\mathrm{TotalCarbIntake} = \mathrm{StapleTotal} + \mathrm{OtherTotal}$$
   $$\mathrm{WeightedGI} = \mathrm{clamp}\left(\frac{\sum C_{\mathrm{dish,eaten}} \cdot GI_{\mathrm{dish}} + 72 \cdot C_{\mathrm{manual}} \cdot I_{\mathrm{staple}}}{\mathrm{TotalCarbIntake}},\ 0,\ 100\right)$$
   同时，各菜品的估算脂肪 $F$ 与蛋白 $P$ 亦严格按对应分类摄入比例（$I_{\mathrm{staple}}, I_{\mathrm{veg}}, I_{\mathrm{meat}}$）缩放累加。

### 4.3 餐后 240 分钟 ΔG 血糖增量动力学模型
相比传统直接用固定系数画光滑峰，新版 `GlucosePredictionEngine.predict()` 引入营养学交互动力学、生理时相与外源胰岛素阻尼：

1. **脂肪/蛋白对非主食碳水的阻尼与有效血糖负荷 $GL_{\mathrm{eff}}$**：
   $$w_{\mathrm{other}} = \mathrm{clamp}(0.55 - 0.005 \cdot F - 0.004 \cdot P,\ 0.30,\ 0.60)$$
   $$GL_{\mathrm{eff}} = \mathrm{StapleTotal} \cdot 1.0 + \mathrm{OtherTotal} \cdot w_{\mathrm{other}}$$
   > 医学含义：精制主食按 `1.0` 全额推升负荷；蔬菜与荤菜中的伴随碳水因纤维、脂质与蛋白包裹，升糖转化效率受到 `0.30–0.60` 阻尼。

2. **胃排空延迟达峰时刻 $t_{\mathrm{peak}}$ 与形状参数 $\alpha$**：
   $$t_{\mathrm{peak}} = \mathrm{clamp}(85 - 35 \cdot \frac{GI_{\mathrm{avg}}}{100} + 0.35 \cdot F + 0.15 \cdot P,\ 40,\ 140)$$
   $$\alpha = \mathrm{clamp}(3.0 - 1.3 \cdot \frac{GI_{\mathrm{avg}}}{100},\ 1.3,\ 3.0)$$

3. **三大生理与治疗调制系数**：
   * **进餐时段权重 $w_{\mathrm{time}}$**（纳入黎明现象生理节律，自动读取系统时间戳）：
     * `05:00 – 10:30`（早餐黎明窗口）：`1.15f`
     * `10:30 – 16:30`（日间高敏窗口）：`1.00f`
     * `16:30 – 次日 05:00`（晚间/加餐窗口）：`1.05f`
   * **当前生理状态乘积权重 $w_{\mathrm{stress}}$**（来自 `PhysiologicalStressTag.combinedFactor`，安全钳位 `[0.65f, 1.85f]`）：
     | 生理状态标签 | 正常状态 | 刚运动完 | 饮酒后 | 高压力/焦虑 | 生理期/孕期 | 熬夜/缺觉 | 生病/发热 | 使用激素药 |
     | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
     | **内部倍率** | `1.00` | `0.80` | `0.85` | `1.15` | `1.15` | `1.20` | `1.25` | `1.35` |
   * **外源胰岛素峰值阻尼 $\mathrm{damping}$**（当用户输入实际注射剂量 $D_{\mathrm{actual}} > 0$ 时激活，基于生理联动参考剂量 $D_{\mathrm{stressRef}} = \mathrm{TotalCarbIntake} / ICR_{\mathrm{eff}}$）：
     $$\mathrm{damping} = \mathrm{clamp}\left(1.12 - 0.32 \cdot \frac{D_{\mathrm{actual}}}{D_{\mathrm{stressRef}}},\ 0.55,\ 1.15\right)$$

4. **归一化峰值 Gamma 血糖曲线与动态置信带**（$t \in [0, 239]$ 分钟，转换常数 $K = 0.05$）：
   $$A = GL_{\mathrm{eff}} \cdot \frac{GI_{\mathrm{avg}}}{100} \cdot 0.05 \cdot k_{\mathrm{user}} \cdot w_{\mathrm{time}} \cdot w_{\mathrm{stress}} \cdot \mathrm{damping}$$
   $$\Delta G(t) = A \cdot \left(\frac{t}{t_{\mathrm{peak}}}\right)^{\alpha} \cdot \exp\left(\alpha \cdot \left(1 - \frac{t}{t_{\mathrm{peak}}}\right)\right)$$
   当 $t = t_{\mathrm{peak}}$ 时，形态核恒等于 $1.0$，峰值严格等于 $A$；若填写餐前基准 $G_0 \in [2.0, 25.0]$，同步映射绝对参照值 $G(t) = G_0 + \Delta G(t)$，并依据 VLM 估重置信度展开阴影包络带 $[\Delta G(1-h),\ \Delta G(1+h)]$（`HIGH`: `h=0.10`、`MEDIUM`: `h=0.15`、`LOW`: `h=0.25`）。

### 4.4 生理状态联动的胰岛素参考色带
在 [InsulinBandCalculator.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/InsulinBandCalculator.kt) 中，基准成人碳水系数为 `CARB_RATIO = 12 g/IU`，经个人倍率（$[0.25, 3.00]$，覆盖 `1:3 至 1:36` 临床全谱系）与当前生理状态系数 $w_{\mathrm{stress}}$ 实时调制：
$$ICR_{\mathrm{eff}} = \mathrm{clamp}\left(\frac{12.0 \cdot \mathrm{carbRatioFactor}}{w_{\mathrm{stress}}},\ 3.0,\ 36.0\right)$$
$$\mathrm{baseIU} = \mathrm{clamp}\left(\frac{\mathrm{TotalCarbIntake}}{ICR_{\mathrm{eff}}},\ \mathrm{minIU},\ \mathrm{maxIU}\right)$$
* **四类剂型临床区间边界**（`InsulinRangeConstants`）：`速效 RAPID (1–20 IU)` · `短效 SHORT (2–25 IU)` · `中效 INTERMEDIATE (4–30 IU)` · `长效 LONG (6–40 IU)`。
* **三段色带划分**：蓝色低负荷 $[\mathrm{minIU},\ 0.7 \cdot \mathrm{baseIU}]$ · 绿色常规参考 $[0.7 \cdot \mathrm{baseIU},\ 1.3 \cdot \mathrm{baseIU}]$ · 红色高负荷 $[1.3 \cdot \mathrm{baseIU},\ \mathrm{maxIU}]$。

---

## 五、 纠偏与自校准机制全解析

为了确保复杂真实环境中“识得准、算得稳、越用越像用户本人”，系统构建了**四个递进层级的纠偏机制**：

```mermaid
flowchart LR
    L1["1. 静态数据纠偏 · 本土库优先 + 生物学上限滤波 + 历史自愈"] --> L2["2. 工程鲁棒纠偏 · Gson缺省净化 + 焦点保护 + 空冒号清洗"]
    L2 --> L3["3. 瞬时生理与分量纠偏 · 7项应激联动 + 211与补充主食本地秒算"]
    L3 --> L4["4. 双闭环 EMA 自校准 · 4.5h通知回访 + 实注剂量与血糖反推 + 幂等防叠加"]
```

### 5.1 第一级：营养数据防幻觉纠偏与历史数据自愈
* **USDA 异常数值生物极值清洗（`NutritionRepositoryImpl.sanitizeCarbs`）**：对命中缓存或外部接口的结果实施物理极值拦截——纯蛋类（非蛋面/蛋糕）`> 5g/100g -> 1.1g`；纯肉水产（非包子/粉面）`> 5g/100g -> 0.2g`；冰粉/爱玉凝胶 `> 5g/100g -> 1.5g`；凉粉/凉皮/魔芋 `> 18g/100g -> 9.2g`；熟食海藻紫菜 `> 15g/100g -> 5.3g`，清洗后反向覆写修正数据库缓存。
* **Stage 2 防爆碳截断**：在 `AnalyzeFoodUseCase` 中核对 Stage 2 模型直出的 `carbs_g`，若内置权威库密度 $\le 5\text{g}/100\text{g}$ 而模型输出高于 $2.5\times$ 预期或 $> 12\text{g}$，强制回拉至 `expected`。
* **旧档加载期自愈（`loadRecord`）**：打开早期保存的餐食记录时，若检测到任一食材的内置权威值与当时缓存 `ingredientCarbsMap` 偏差 $> 3.0\text{g}/100\text{g}$，自动静默触发 `runRecalculation()` 用新算法修复重算。

### 5.2 第二级：工程解析与时间统计边界纠偏
* **Gson 缺省非空净化（`.sanitized()`）**：防止局部识别 JSON 缺少可选数组/字符串字段导致 Data Class `.copy()` 运行时异常。
* **时间戳锁定（`recordDate`）**：首次保存记录即固化原始进餐时间戳，后期调滑块或做餐后反馈更新记录时严格沿用原 `recordDate`，绝不导致昨晚的餐食在修改后窜入“今天”。
* **防输入抖动与文案清洗**：所有浮点输入框（餐前血糖、实际注射剂量、餐后实测血糖）均内置聚焦锁（`isFocused`）防输入小数点瞬间被格式化吞字；`FocusPeriodAnalyzer.cleanReminderLines` 统一清洗模型返回的多余空冒号首行并按风险等级兜底具体建议；档案碳水分解 `extractCarbBreakdown` 显式累加 `manualStapleCarbsG * effectiveStapleIntake` 防止补充主食被错误归入蔬菜。

### 5.3 第三级：冷启动与瞬时开环纠偏
* **冷启动个性初始化**：`coldStartKUser(age, weightKg, diabetesType)` 根据用户档案冷启动基线敏感度（如高龄 `>= 60` 偏移 `+0.12`、高体重 `>= 85kg` `+0.18`、2 型 `+0.08`、妊娠 `+0.10`、年轻 `<= 25` `-0.05`），避免所有用户共享完全呆板的 `k = 1.0` 起点。
* **即时调参联动**：点选生理标签或滑动 211 滑块时，以毫秒级纯粹端侧算力同步联动净碳水、加权 GI、ΔG 置信曲线与胰岛素色带参考基线。

### 5.4 第四级：双闭环 EMA 渐进式自校准引擎（核心闭环）
在 [GlucosePredictionEngine.kt](app/src/main/java/com/example/diabetesassistant/domain/algorithm/GlucosePredictionEngine.kt) 中，学习率 $\eta = 0.20$，单步比值严格钳位于 $[0.82, 1.18]$（防止单餐偶然异常把长期档案大幅带偏），全局敏感度与碳水比分别守护在临床宽边界 $k_{\mathrm{user}} \in [0.30, 3.50]$ 与 $\mathrm{carbRatioFactor} \in [0.25, 3.00]$（`1:3 至 1:36`）。

```mermaid
sequenceDiagram
    participant User as "用户 / 手机端"
    participant VM as "ArchiveDetail / Receiver"
    participant WM as "WorkManager (270min)"
    participant Engine as "GlucosePredictionEngine (EMA)"
    participant DB as "Room (HealthProfile v7 & FoodRecord)"

    User->>VM: "保存餐食档案 (可选填实注剂量 / 生理标签)"
    VM->>DB: "固化 recordDate 与当前档案快照"
    VM->>WM: "入队 4.5 小时唯一回访任务"
    Note over WM,User: "约 4.5 小时后若仍为 PENDING 状态"
    WM-->>User: "推送本地通知 [偏低 | 平稳 | 偏高]"
    User->>VM: "通知快捷点击 或 详情页提交体感反馈"
    VM->>Engine: "传入该餐锚定基线 baseK/baseFactor 与 stressFactor"
    Engine-->>VM: "剥离应激后按 Path A/B/C 执行 EMA 更新"
    VM->>DB: "持久化更新 k_user / carb_ratio_factor / calibration_count"
    VM->>VM: "触发重算刷新本餐曲线与参考色带（同餐幂等不叠加）"
```

#### 核心三条收敛路径（`calibrateFromFeedback`）
在进行任何反推前，引擎先剥离当餐临时生理应激：$D_{\mathrm{resting}} = D_{\mathrm{actual}} / w_{\mathrm{stress}}$，确保**“因发烧/熬夜多打的胰岛素”不会被错误写成用户平时静息状态下的碳水比**。随后根据用户当餐数据完整度自动路由三条路径：

* **路径 A：拥有可选餐后+餐前实测血糖（高精度路径）**
  * 直接计算真实血糖增量比值 $r = \mathrm{clamp}(\Delta G_{\mathrm{actual}} / \Delta G_{\mathrm{pred}},\ 0.82,\ 1.18)$，通过 EMA 收敛个人敏感度：$k_{\mathrm{new}} = (1-\eta) k_{\mathrm{old}} + \eta (k_{\mathrm{old}} \cdot r)$；
  * 结合餐后实测值是否触及低血糖（$\le 3.9\ \mathrm{mmol/L}$）或高血糖（$\ge 10.0\ \mathrm{mmol/L}$）及实注剂量协同调节 `carbRatioFactor`。
* **路径 B：核心日常场景 —— 无指尖血，仅凭“实际注射剂量 + 餐后 4–6h 偏低/平稳/偏高”**
  * 计算当餐观测等效因子 $\mathrm{factor}_{\mathrm{obs}} = (\mathrm{TotalCarbs} / D_{\mathrm{resting}}) / 12$ 以及实际剂量相对原基准参考剂量的比值 $\mathrm{doseVsRef} = D_{\mathrm{resting}} / D_{\mathrm{ref}}$：
    * **反馈「平稳」**：说明本餐实注剂量恰恰覆盖住了碳水负荷，系统令静息 `carbRatioFactor` 按 EMA 向 $\mathrm{factor}_{\mathrm{obs}}$ 收敛，并按 $\mathrm{doseVsRef}$ 同步微调 $k_{\mathrm{user}}$；
    * **反馈「偏低」—— 过量追加防御（Clinical Guardrail）**：若 $\mathrm{doseVsRef} > 1.15$，引擎识别这是**“患者主动追加过量导致的低血糖”而非体质变敏感**——此时**保持静息 $k_{\mathrm{user}}$ 不变**，仅保守放大 `carbRatioFactor`（降低未来推荐剂量）；仅在常规剂量下仍偏低时才同步下调 $k_{\mathrm{user}}$；
    * **反馈「偏高」**：进一步收紧 `carbRatioFactor`（提高未来参考推荐剂量），并在非明显欠注（$\mathrm{doseVsRef} \ge 0.85$）场景上调 $k_{\mathrm{user}}$。
* **路径 C：未填注射剂量，仅单点「偏低 / 平稳 / 偏高」**
  * 平稳则维持基线；偏低/偏高则分别按温和步长（`±10%` 敏感度 / `±6%–8%` 碳水倍率）经 $\eta = 0.20$ 平滑收敛。

#### 同餐基线锚定与幂等重算防线
* 用户首次在某条餐食记录提交反馈时，[CameraRecognitionViewModel.kt](app/src/main/java/com/example/diabetesassistant/camera/CameraRecognitionViewModel.kt) 与 [PostMealFeedbackReceiver.kt](app/src/main/java/com/example/diabetesassistant/notification/PostMealFeedbackReceiver.kt) 会将该餐**校准前的原始档案快照**锚定写入 `calibrationBaseKUser`、`calibrationBaseCarbRatioFactor`、`calibrationBaseCount`。
* 无论是同一条记录里反复点击「平稳」，从「偏高」改点「平稳」，还是在回访后回过头补填/修改当餐实际注射剂量或生理状态标签，系统都会调用 `reapplyCalibrationIfAlreadySubmitted()` **基于该餐原始锚点从头幂等重算**，做到**修改即时生效、连续误触零叠加偏移**。

---

## 六、 视觉系统与微交互规范

系统基于 Material 3 与自研主题 Token 打造临床级高可读性与温润微交互质感：

| 视觉/交互层 | 实现文件 | 设计语言与工程要点 |
| :--- | :--- | :--- |
| **深浅双模色板** | [HealthPalette.kt](app/src/main/java/com/example/diabetesassistant/ui/theme/HealthPalette.kt) · [Theme.kt](app/src/main/java/com/example/diabetesassistant/ui/theme/Theme.kt) | 支持跟随系统/浅色/深色（OLED 低眩光 `#0E1612` 底色）；全应用主色 `#227B4E` / `#4CAF7A`；统一消融多余多层框线，采用轻柔粉彩底块填充。 |
| **排版与对齐** | [Type.kt](app/src/main/java/com/example/diabetesassistant/ui/theme/Type.kt) | 全部数值指标、图表读数、日历与参考区间使用 `tabular()`（等宽数字 `tnum`），消除动态数值跳动抖动。 |
| **玻璃表面与环境光** | [GlassCard.kt](app/src/main/java/com/example/diabetesassistant/ui/components/GlassCard.kt) · [AmbientGlowBackground.kt](app/src/main/java/com/example/diabetesassistant/ui/components/AmbientGlowBackground.kt) | 结合 `Haze 1.7.1` 磨砂材质、微弱渐变描边高光及低对比缓动环境光晕构建立体层级。 |
| **定制矢量与插画** | `Icons Lucide Android` · `res/drawable-nodpi/` | 全项目 100% 统一为 `Lucide` 线性扁平图标；空状态与拍照引导内置定制高精医疗插画 `illu_empty_plate.png` / `illu_capture_hero.png`。 |
| **物理学微交互组件** | [BoidsLoadingOverlay.kt](app/src/main/java/com/example/diabetesassistant/ui/components/BoidsLoadingOverlay.kt) · [GooeyFloatingMenu.kt](app/src/main/java/com/example/diabetesassistant/ui/components/GooeyFloatingMenu.kt) · [SpringSegmentedCapsule.kt](app/src/main/java/com/example/diabetesassistant/ui/components/SpringSegmentedCapsule.kt) | Canvas 实时模拟群鸟 Boids 流体识别加载遮罩（两阶段形态切换）、自适应粘连悬浮底栏、物理弹簧滑块分段胶囊。 |

---

## 七、 工程目录、测试矩阵与本地构建

### 7.1 代码目录结构
```text
app/src/main/java/com/example/diabetesassistant/
├── camera/                   # CameraX多图暂存、端侧BitmapCropper裁切、7层详情工作台、ViewModel
├── data/
│   ├── local/                # Room数据库(Schema v7)、DAO与实体、BuiltInCarbFallback本土成分库、DataStore
│   ├── model/                # DishRecognitionResult(含sanitized与FoodCategory三分类)、胰岛素与血糖参数模型
│   ├── remote/               # DeepSeek & USDA Retrofit API、ApiKeyProvider、RetryInterceptor
│   └── repository/           # AiRepository(视觉/流式问答)、NutritionRepository(三级纠偏)、Food/User仓库
├── di/                       # Hilt AppModule 全局依赖注入配置
├── domain/
│   ├── algorithm/            # GlucosePredictionEngine(ΔG+EMA)、CarbAndGiCalculator、InsulinBandCalculator、FocusPeriodAnalyzer
│   ├── privacy/              # PrivacyDataMasker 端侧健康PII脱敏器
│   ├── search/               # MedicalSearchProvider 临床指南+网络摘要双源检索
│   └── usecase/              # AnalyzeFoodUseCase(两阶段识别与即时重算)、CalculateInsulinBandUseCase 等
├── navigation/               # AppNavHost 与路由定义
├── notification/             # WorkManager 270分钟定时检查 Worker、快捷反馈 BroadcastReceiver 与通知助手
└── ui/
    ├── components/           # Boids粒子遮罩、ΔG置信曲线画布、粘连悬浮底栏、弹簧胶囊、GlassCard
    ├── screens/              # AuthOnboarding、Home、Archive(Fitonist看板+日历)、AiAssistant、Life
    └── theme/                # HealthPalette、Theme、Tabular Type 排版系统
```

### 7.2 单元测试矩阵（共 11 个测试套件 · 99 项单元测试）
所有核心算法、数据库兼容与 Prompt 安全底线均具备自动化 JUnit 覆盖：
1. [GlucosePredictionEngineTest.kt](app/src/test/java/com/example/diabetesassistant/domain/algorithm/GlucosePredictionEngineTest.kt)（9 项）：验证 `1:3 至 1:36` 与 $k_{\mathrm{user}}$ 临床宽跨度、主食/脂蛋胃排空延迟、黎明权重与置信带半宽、三路径 EMA 反推收敛、**过量追加低血糖不误杀 $k_{\mathrm{user}}$ 防御**、应激系数剥离还原及生理联动胰岛素色带动态缩放。
2. [ThreeTierModelTest.kt](app/src/test/java/com/example/diabetesassistant/domain/algorithm/ThreeTierModelTest.kt)（15 项）：211 三元组分质量守恒公理、`AnalysisResultJson` 历史兼容性、蔬菜动物名排除保护、`extractCarbBreakdown` 纳入并按 `stapleIntake` 缩放补充主食、Gson 局部 JSON `.sanitized()` 抗崩溃测试。
3. [Phase3AlgorithmTest.kt](app/src/test/java/com/example/diabetesassistant/domain/algorithm/Phase3AlgorithmTest.kt)（9 项）：端到端 7 步碳水/GI/曲线/色带与 `FocusPeriodAnalyzer.cleanReminderLines` 空冒号首行清洗测试。
4. [CarbAndGiCalculatorTest.kt](app/src/test/java/com/example/diabetesassistant/domain/algorithm/CarbAndGiCalculatorTest.kt)（17 项）：碳水密度叠加与边界保护。
5. [BuiltInCarbFallbackTest.kt](app/src/test/java/com/example/diabetesassistant/data/local/BuiltInCarbFallbackTest.kt)（11 项）：本土粉面/冰粉/凉粉/泡发汤料精确与最长词优先匹配。
6. [NutritionRepositoryImplTest.kt](app/src/test/java/com/example/diabetesassistant/data/repository/NutritionRepositoryImplTest.kt)（6 项）：三级优先顺序与 `sanitizeCarbs` 脏缓存自愈清洗测试。
7. [AnalyzeFoodPromptTest.kt](app/src/test/java/com/example/diabetesassistant/domain/usecase/AnalyzeFoodPromptTest.kt)（6 项）：两阶段多碗分离（含续面/加粉/大汤碗）、高水凝胶与泡发干货 Prompt 契约校验。
8. [FoodRecordTimestampTest.kt](app/src/test/java/com/example/diabetesassistant/data/local/FoodRecordTimestampTest.kt)（11 项）：`recordDate` 原始时间戳不可变固化校验。
9. [PrivacyDataMaskerTest.kt](app/src/test/java/com/example/diabetesassistant/domain/privacy/PrivacyDataMaskerTest.kt)（2 项）：端侧 PII 脱敏校验。
10. [AppStateViewModelTest.kt](app/src/test/java/com/example/diabetesassistant/ui/screens/AppStateViewModelTest.kt)（12 项）与 [ExampleUnitTest.kt](app/src/test/java/com/example/diabetesassistant/ExampleUnitTest.kt)（1 项）。

### 7.3 本地配置、测试与安装
1. **配置环境变量**：在根目录 `local.properties`（已列入 `.gitignore`）中填写 Android SDK 与 API Key：
   ```properties
   sdk.dir=YOUR_ANDROID_SDK_PATH
   DEEPSEEK_API_KEY=your_deepseek_api_key
   USDA_API_KEY=your_usda_fdc_api_key
   ```
2. **运行全量单元测试**：
   ```powershell
   .\gradlew testDebugUnitTest --no-daemon
   ```
3. **编译并部署至真机 Debug 包**：
   ```powershell
   .\gradlew assembleDebug --no-daemon
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```
   *(若同时连接有线 USB 与无线 ADB 设备，可通过 `adb -s <设备序列号> install -r app\build\outputs\apk\debug\app-debug.apk` 指定目标设备)*

---

## 八、 医疗合规与免责声明

本软件输出的所有食物碳水含量估算、加权 GI、餐后 240 分钟 ΔG 增量模拟曲线与阴影置信带、个人胰岛素参考剂量区间及 AI 顾问答复，均基于公开营养成分表、内分泌数学模型与公开发表的临床指南整理，**仅用于日常饮食记录、代谢趋势复盘与自我健康管理参考，绝不构成任何临床医疗诊断、处方或急症处置依据**。在调整任何胰岛素剂量、更改用药方案或遇突发高/低血糖症状时，请务必严格遵循执业医师或内分泌专科医生的面诊指导。
