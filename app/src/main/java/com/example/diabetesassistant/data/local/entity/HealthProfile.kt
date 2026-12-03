package com.example.diabetesassistant.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 健康档案实体。
 */
@Entity(
    tableName = "health_profiles",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("user_id", unique = true)],
)
data class HealthProfile(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "user_id")
    val userId: Long,
    @ColumnInfo(name = "diabetes_type")
    val diabetesType: String,
    @ColumnInfo(name = "insulin_type")
    val insulinType: String,
    @ColumnInfo(name = "insulin_min")
    val insulinMin: Float?,
    @ColumnInfo(name = "insulin_max")
    val insulinMax: Float?,
    @ColumnInfo(name = "weight_kg")
    val weightKg: Float?,
    @ColumnInfo(name = "height_cm")
    val heightCm: Float?,
    @ColumnInfo(name = "age")
    val age: Int? = null,
    @ColumnInfo(name = "k_user", defaultValue = "1.0")
    val kUser: Float = 1.0f,
    @ColumnInfo(name = "carb_ratio_factor", defaultValue = "1.0")
    val carbRatioFactor: Float = 1.0f,
    @ColumnInfo(name = "calibration_count", defaultValue = "0")
    val calibrationCount: Int = 0,
)
