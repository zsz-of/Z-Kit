package com.zsz.zkit.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import com.zsz.zkit.core.ZKitRepository.QrMatrix

/** 把 Rust 核心返回的模块矩阵渲染成带 4 模块静区的白底二维码。 */
object QrBitmap {
    fun fromMatrix(matrix: QrMatrix, modulePx: Int = 8): Bitmap {
        val quiet = 4 * modulePx
        val size = (matrix.width + 8) * modulePx
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val rowIn = y >= quiet && y < size - quiet
            val my = (y - quiet) / modulePx
            for (x in 0 until size) {
                val colIn = x >= quiet && x < size - quiet
                val mx = (x - quiet) / modulePx
                val dark = rowIn && colIn && matrix.isDark(mx, my)
                pixels[y * size + x] = if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /** 保存到系统相册（Pictures/Z-Kit赞助二维码）。 */
    fun saveToGallery(context: Context, bitmap: Bitmap, fileName: String): Boolean = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Z-Kit赞助二维码")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "Z-Kit赞助二维码"
            ).apply { mkdirs() }
            java.io.FileOutputStream(File(dir, "$fileName.png")).use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        true
    }.getOrDefault(false)
}
