package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.model.AspectRatioOption
import com.example.model.EditAdjustmentState
import com.example.model.NormalizedRect
import com.example.processing.FilterMath
import com.example.processing.OffscreenGlPhotoRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class MediaStorePhotoRepository(private val context: Context) {

    /**
     * Memory-safe bitmap decoder with EXIF rotation correction and power-of-2 subsampling
     * tailored for Samsung A12 Nacho (3-6 GB RAM) to prevent OOM on 48MP sensor captures.
     */
    suspend fun decodeBitmapSafe(uri: Uri, maxDimension: Int): Bitmap? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var inSampleSize = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / (inSampleSize * 2) >= maxDimension) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val orientation = resolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val oriented = applyExifOrientation(raw, orientation)
        if (oriented !== raw) raw.recycle()

        scaleDownIfNeeded(oriented, maxDimension)
    }

    suspend fun decodeJpegBytesSafe(
        jpegBytes: ByteArray,
        maxDimension: Int,
        mirrorHorizontal: Boolean
    ): Bitmap? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var inSampleSize = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / (inSampleSize * 2) >= maxDimension) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, decodeOpts)
            ?: return@withContext null

        val orientation = jpegBytes.inputStream().use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }

        var processed = applyExifOrientation(raw, orientation)
        if (processed !== raw) raw.recycle()

        if (mirrorHorizontal) {
            val matrix = Matrix().apply { postScale(-1f, 1f) }
            val mirrored = Bitmap.createBitmap(
                processed, 0, 0, processed.width, processed.height, matrix, true
            )
            if (mirrored !== processed) processed.recycle()
            processed = mirrored
        }

        scaleDownIfNeeded(processed, maxDimension)
    }

    fun cropToAspectRatio(source: Bitmap, aspect: AspectRatioOption): Bitmap {
        val targetRatio = aspect.ratio
        val srcW = source.width
        val srcH = source.height
        val srcRatio = srcW.toFloat() / srcH.toFloat()
        if (abs(srcRatio - targetRatio) < 0.02f) return source

        val cropW: Int
        val cropH: Int
        if (srcRatio > targetRatio) {
            cropH = srcH
            cropW = (srcH * targetRatio).roundToInt().coerceIn(1, srcW)
        } else {
            cropW = srcW
            cropH = (srcW / targetRatio).roundToInt().coerceIn(1, srcH)
        }
        val x = ((srcW - cropW) / 2).coerceAtLeast(0)
        val y = ((srcH - cropH) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(source, x, y, cropW, cropH)
    }

    fun applyGeometryTransforms(source: Bitmap, state: EditAdjustmentState): Bitmap {
        var current = source
        val needsFlipOrRotate =
            state.rotation90Steps % 4 != 0 || state.flipHorizontal || state.flipVertical
        if (needsFlipOrRotate) {
            val m = Matrix()
            if (state.flipHorizontal) m.postScale(-1f, 1f)
            if (state.flipVertical) m.postScale(1f, -1f)
            val rotDeg = ((state.rotation90Steps % 4) + 4) % 4 * 90f
            if (rotDeg != 0f) m.postRotate(rotDeg)
            val transformed = Bitmap.createBitmap(current, 0, 0, current.width, current.height, m, true)
            current = transformed
        }

        if (abs(state.straightenDegrees) > 0.15f) {
            val rad = Math.toRadians(abs(state.straightenDegrees).toDouble())
            val w = current.width.toFloat()
            val h = current.height.toFloat()
            // Zoom slightly during straighten so rotated corners stay filled inside the frame
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val scale = max(
                (w * cosA + h * sinA) / w,
                (w * sinA + h * cosA) / h
            )
            val m = Matrix().apply {
                postRotate(state.straightenDegrees, w / 2f, h / 2f)
                postScale(scale, scale, w / 2f, h / 2f)
            }
            val straightened = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(straightened)
            val paint = android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG
            )
            canvas.drawBitmap(current, m, paint)
            if (current !== source) current.recycle()
            current = straightened
        }

        if (!state.cropRect.isFull) {
            val rect: NormalizedRect = state.cropRect
            val leftPx = (rect.left * current.width).roundToInt().coerceIn(0, current.width - 2)
            val topPx = (rect.top * current.height).roundToInt().coerceIn(0, current.height - 2)
            val rightPx = (rect.right * current.width).roundToInt().coerceIn(leftPx + 1, current.width)
            val bottomPx = (rect.bottom * current.height).roundToInt().coerceIn(topPx + 1, current.height)
            val cropped = Bitmap.createBitmap(
                current,
                leftPx,
                topPx,
                max(1, rightPx - leftPx),
                max(1, bottomPx - topPx)
            )
            if (current !== source) current.recycle()
            current = cropped
        }

        return current
    }

    suspend fun renderAndSaveEditedPhoto(
        sourceUri: Uri,
        state: EditAdjustmentState,
        maxDimension: Int
    ): Uri? = withContext(Dispatchers.IO) {
        val base = decodeBitmapSafe(sourceUri, maxDimension) ?: return@withContext null
        val geometry = applyGeometryTransforms(base, state)
        if (geometry !== base) base.recycle()

        val uniforms = FilterMath.fromEditorState(state)
        val graded = OffscreenGlPhotoRenderer.render(geometry, uniforms)
        if (graded !== geometry) geometry.recycle()

        val saved = saveBitmapToGallery(graded, prefix = "LUMINA_EDIT")
        graded.recycle()
        saved
    }

    suspend fun saveBitmapToGallery(
        bitmap: Bitmap,
        prefix: String = "LUMINA",
        jpegQuality: Int = 94
    ): Uri? = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val displayName = "${prefix}_${timestamp}.jpg"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/LuminaCam"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return@withContext uri
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                return@withContext null
            }
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                "LuminaCam"
            ).apply { mkdirs() }
            val file = File(dir, displayName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(file.absolutePath),
                arrayOf("image/jpeg"),
                null
            )
            Uri.fromFile(file)
        }
    }

    suspend fun findLatestAppPhoto(): Uri? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%LuminaCam%")
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    return@withContext Uri.withAppendedPath(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id.toString()
                    )
                }
            }
        } catch (_: Throwable) {
        }
        null
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f)
                m.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / maxSide.toFloat()
        val targetW = max(1, (bitmap.width * ratio).roundToInt())
        val targetH = max(1, (bitmap.height * ratio).roundToInt())
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
