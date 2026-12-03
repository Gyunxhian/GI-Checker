package com.example.diabetesassistant.data.model

import com.google.gson.annotations.SerializedName

/**
 * 归一化菜品边框坐标 [ymin, xmin, ymax, xmax]（支持 0~1 浮点或 0~1000 VLM 坐标系，端侧自动归一化）。
 */
data class BoundingBox(
    @SerializedName("ymin")
    val ymin: Float,
    @SerializedName("xmin")
    val xmin: Float,
    @SerializedName("ymax")
    val ymax: Float,
    @SerializedName("xmax")
    val xmax: Float,
) {
    fun normalized(): BoundingBox {
        val maxVal = maxOf(ymin, xmin, ymax, xmax)
        val scale = if (maxVal > 1.5f) 1000f else 1f
        val y1 = (ymin / scale).coerceIn(0f, 1f)
        val x1 = (xmin / scale).coerceIn(0f, 1f)
        val y2 = (ymax / scale).coerceIn(0f, 1f)
        val x2 = (xmax / scale).coerceIn(0f, 1f)
        return BoundingBox(
            ymin = minOf(y1, y2),
            xmin = minOf(x1, x2),
            ymax = maxOf(y1, y2),
            xmax = maxOf(x1, x2),
        )
    }

    fun isValidArea(minAreaRatio: Float = 0.025f): Boolean {
        val n = normalized()
        val area = (n.ymax - n.ymin) * (n.xmax - n.xmin)
        return area >= minAreaRatio && (n.ymax - n.ymin) > 0.05f && (n.xmax - n.xmin) > 0.05f
    }

    companion object {
        fun fromList(coords: List<Float>?): BoundingBox? {
            if (coords == null || coords.size < 4) return null
            return BoundingBox(coords[0], coords[1], coords[2], coords[3]).normalized()
        }
    }
}

/**
 * AI 菜品识别返回模型。
 */
data class DishRecognitionResult(
    @SerializedName("dishes")
    val dishes: List<Dish> = emptyList(),
    @SerializedName("coin_detected")
    val coinDetected: Boolean = false,
    @SerializedName("confidence")
    val overallConfidence: String? = null,
) {
    /**
     * 净化 Gson 通过 Unsafe 反序列化可能产生的运行时 null 集合或缺失字段，避免后续 data class .copy() 抛空指针。
     */
    @Suppress("USELESS_ELVIS")
    fun sanitized(): DishRecognitionResult {
        val safeDishes = (dishes as List<Dish>?).orEmpty().map { it.sanitized() }
        return DishRecognitionResult(
            dishes = safeDishes,
            coinDetected = coinDetected,
            overallConfidence = overallConfidence,
        )
    }
}

/**
 * 菜品模型（兼容旧单轮与两阶段 Detect-then-Estimate 字段）。
 */
data class Dish(
    @SerializedName("dish_name")
    val dishName: String = "",
    @SerializedName("ingredients")
    val ingredients: List<Ingredient> = emptyList(),
    @SerializedName("category")
    val category: String? = null,
    @SerializedName("image_index")
    val imageIndex: Int = 0,
    @SerializedName("box_2d")
    val box2d: List<Float>? = null,
    @SerializedName("bounding_box")
    val boundingBox: BoundingBox? = null,
    @SerializedName("cropped_image_path")
    val croppedImagePath: String? = null,
    @SerializedName("container_desc")
    val containerDesc: String? = null,
    @SerializedName("carbs_g")
    val carbsG: Float? = null,
    @SerializedName("fat_g")
    val fatG: Float? = null,
    @SerializedName("protein_g")
    val proteinG: Float? = null,
    @SerializedName("gi_value")
    val giValue: Float? = null,
    @SerializedName("confidence")
    val confidence: String? = null,
) {
    @Suppress("USELESS_ELVIS")
    fun sanitized(): Dish {
        val safeName = (dishName as String?)?.trim().orEmpty().ifBlank { "未知菜品" }
        val safeIngredients = (ingredients as List<Ingredient>?).orEmpty().map { it.sanitized() }
        return Dish(
            dishName = safeName,
            ingredients = safeIngredients,
            category = category,
            imageIndex = imageIndex,
            box2d = box2d,
            boundingBox = boundingBox,
            croppedImagePath = croppedImagePath,
            containerDesc = containerDesc,
            carbsG = carbsG,
            fatG = fatG,
            proteinG = proteinG,
            giValue = giValue,
            confidence = confidence,
        )
    }

    fun resolvedBoundingBox(): BoundingBox? {
        return boundingBox?.normalized() ?: BoundingBox.fromList(box2d)
    }

    @Suppress("USELESS_ELVIS")
    fun resolvedCategory(): FoodCategory {
        if (!category.isNullOrBlank()) {
            return FoodCategory.from(category, dishName)
        }
        val ingCategories = (ingredients as List<Ingredient>?).orEmpty().map { it.foodCategory }
        return when {
            ingCategories.contains(FoodCategory.STAPLE) -> FoodCategory.STAPLE
            ingCategories.all { it == FoodCategory.MEAT } && ingCategories.isNotEmpty() -> FoodCategory.MEAT
            else -> FoodCategory.from(null, dishName)
        }
    }
}

/**
 * 食物三类划分（基于临床 211 餐盘法）。
 * STAPLE: 主食（粉、面、饭、粥、包点、薯类等）
 * VEGETABLE: 素/蔬菜（高纤维、低碳水、低GI）
 * MEAT: 荤/蛋白（肉、蛋、奶、水产）
 */
enum class FoodCategory(val label: String) {
    STAPLE("主食"),
    VEGETABLE("素"),
    MEAT("荤");

    companion object {
        private val STAPLE_KEYWORDS = listOf(
            "米饭", "大米", "糙米", "糯米", "杂粮饭", "炒饭", "盖浇饭", "拌饭", "煲仔饭", "稀饭", "粥",
            "面条", "拉面", "意面", "炒面", "拌面", "冷面", "汤面", "热干面", "泡面", "刀削面", "挂面", "乌冬面", "方便面",
            "水饺", "饺子", "煎饺", "蒸饺", "锅贴", "馄饨", "云吞", "抄手",
            "包子", "生煎包", "小笼包", "灌汤包", "馒头", "花卷", "烧麦", "烧卖", "窝头", "窝窝头",
            "饼", "披萨", "面包", "吐司", "凉皮", "凉粉",
            "土豆", "马铃薯", "红薯", "地瓜", "紫薯", "芋头", "山药", "玉米",
            "年糕", "麦片", "燕麦", "米粉", "细米粉", "米线", "河粉", "粉丝", "粉条", "通心粉",
            "续面", "续粉", "加面", "加粉",
            "油条", "麻花", "油饼", "粽子", "粽", "汤圆", "元宵", "宽粉", "酸辣粉", "螺蛳粉", "抓饭", "炒米", "莜麦", "荞麦", "青稞"
        )

        private val MEAT_KEYWORDS = listOf(
            "肉", "鸡", "鸭", "鹅", "猪", "牛", "羊", "鱼", "虾", "蟹", "海鲜",
            "蛋", "培根", "香肠", "火腿", "排骨", "翅", "爪", "蹄", "肚", "肠", "肝", "贝", "蛤", "蚝", "奶", "芝士", "酸奶"
        )

        private val VEGETABLE_EXCLUSIONS = listOf(
            "鸡毛菜", "鸡腿菇", "蟹味菇", "羊肚菌", "牛油果", "牛蒡", "鱼腥草", "鸡蛋果", "鸡冠花", "鸭掌木", "猪笼草", "牛奶果"
        )

        fun from(category: String?, name: String? = null): FoodCategory {
            val cat = category?.trim()?.lowercase() ?: ""
            val n = name?.trim()?.lowercase() ?: ""

            if (cat == "主食" || cat == "staple" || cat.contains("主食")) {
                return STAPLE
            }
            if (n.isNotEmpty() && STAPLE_KEYWORDS.any { n.contains(it) }) {
                return STAPLE
            }

            val isExplicitVeg = cat == "素" || cat == "veg" || cat == "vegetable" || cat.contains("素")
            if (isExplicitVeg) {
                return VEGETABLE
            }

            if (cat == "荤" || cat == "meat" || cat == "protein" || cat.contains("荤")) {
                return MEAT
            }
            val isVegetarianName = VEGETABLE_EXCLUSIONS.any { n.contains(it) }
            if (!isVegetarianName && n.isNotEmpty() && MEAT_KEYWORDS.any { n.contains(it) }) {
                return MEAT
            }

            return VEGETABLE
        }
    }
}

/**
 * 原料模型（Stage 2 直接贡献碳水与脂肪蛋白支持）。
 */
data class Ingredient(
    @SerializedName("name")
    val name: String = "",
    @SerializedName("category")
    val category: String = "",
    @SerializedName("weight_g")
    val weightG: Float = 0f,
    @SerializedName("cooking_method")
    val cookingMethod: String = "煮",
    @SerializedName("gi_value")
    val giValue: Float = 55f,
    @SerializedName("name_en")
    val nameEn: String? = null,
    @SerializedName("carbs_g")
    val carbsG: Float? = null,
    @SerializedName("fat_g")
    val fatG: Float? = null,
    @SerializedName("protein_g")
    val proteinG: Float? = null,
) {
    @Suppress("USELESS_ELVIS")
    fun sanitized(): Ingredient {
        return Ingredient(
            name = (name as String?)?.trim().orEmpty().ifBlank { "未知食材" },
            category = (category as String?)?.trim().orEmpty().ifBlank { "素" },
            weightG = weightG,
            cookingMethod = (cookingMethod as String?)?.trim().orEmpty().ifBlank { "煮" },
            giValue = giValue,
            nameEn = nameEn,
            carbsG = carbsG,
            fatG = fatG,
            proteinG = proteinG,
        )
    }

    val foodCategory: FoodCategory
        get() = FoodCategory.from(category, name)
}
