package com.example.diabetesassistant.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.diabetesassistant.data.model.BoundingBox
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "Diabetes|BitmapCropper"

/**
 * 端侧菜品自动裁切器。
 * 依据 Stage 1 VLM 返回的归一化坐标 [ymin, xmin, ymax, xmax] 安全裁切单菜高清晰度缩略图，
 * 用于展示菜品独立卡片及 Stage 2 聚焦重算。
 */
@Singleton
class BitmapCropper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun cropDish(
        imageUriString: String,
        box: BoundingBox?,
        dishIndex: Int,
        marginRatio: Float = 0.06f,
    ): String? {
        if (box == null || !box.isValidArea()) return null
        return try {
            val uri = Uri.parse(imageUriString)
            val decoded = decodeOrientedBitmap(uri) ?: return null
            val n = box.normalized()

            val expandedXMin = (n.xmin - marginRatio).coerceIn(0f, 1f)
            val expandedYMin = (n.ymin - marginRatio).coerceIn(0f, 1f)
            val expandedXMax = (n.xmax + marginRatio).coerceIn(0f, 1f)
            val expandedYMax = (n.ymax + marginRatio).coerceIn(0f, 1f)

            val left = (expandedXMin * decoded.width).toInt().coerceIn(0, decoded.width - 1)
            val top = (expandedYMin * decoded.height).toInt().coerceIn(0, decoded.height - 1)
            val right = (expandedXMax * decoded.width).toInt().coerceIn(left + 1, decoded.width)
            val bottom = (expandedYMax * decoded.height).toInt().coerceIn(top + 1, decoded.height)

            val cropW = right - left
            val cropH = bottom - top
            if (cropW < 32 || cropH < 32) {
                return null
            }

            val cropped = Bitmap.createBitmap(decoded, left, top, cropW, cropH)
            val dir = File(context.filesDir, "dish_crops").apply { mkdirs() }
            val outFile = File(dir, "crop_${System.currentTimeMillis()}_$dishIndex.jpg")
            FileOutputStream(outFile).use { fos ->
                cropped.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
            if (cropped != decoded) {
                cropped.recycle()
            }
            decoded.recycle()
            Uri.fromFile(outFile).toString()
        } catch (e: Exception) {
            Log.w(TAG, "端侧裁切失败(将平滑回退原图): ${e.message}")
            null
        }
    }

    private fun decodeOrientedBitmap(uri: Uri): Bitmap? {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null

        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return raw

        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated != raw) raw.recycle()
        return rotated
    }
}
