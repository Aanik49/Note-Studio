package com.notestudio.app.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.media.ExifInterface
import android.os.Build
import com.notestudio.app.domain.PAPER_HEIGHT
import com.notestudio.app.domain.Stroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

const val DRAWING_WIDTH = 1080
val DRAWING_HEIGHT = (DRAWING_WIDTH * PAPER_HEIGHT).toInt()

/** Decodes no larger than needed and upright. Null when the bytes are not a picture. */
suspend fun loadBitmap(bytes: ByteArray, maxPx: Int): Bitmap? = withContext(Dispatchers.IO) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                decoder.setTargetSampleSize(sampleSize(maxOf(info.size.width, info.size.height), maxPx))
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options()
            options.inSampleSize = sampleSize(maxOf(bounds.outWidth, bounds.outHeight), maxPx)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let { upright(it, bytes) }
        }
    } catch (e: IOException) {
        null
    }
}

private fun sampleSize(largest: Int, maxPx: Int): Int {
    var sample = 1
    while (largest / (sample * 2) >= maxPx) sample *= 2
    return sample
}

/** Android 8 ignores the camera's rotation tag, so apply it here. */
private fun upright(bitmap: Bitmap, bytes: ByteArray): Bitmap {
    val degrees = when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return bitmap
    }
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

/** The one renderer for both the screen and the saved picture. [width] is the paper width in pixels. */
fun renderStrokes(canvas: Canvas, strokes: List<Stroke>, width: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    strokes.forEach { stroke ->
        paint.color = stroke.color
        paint.strokeWidth = stroke.width * width
        val first = stroke.points.firstOrNull() ?: return@forEach
        if (stroke.points.size == 1) {
            canvas.drawPoint(first.x * width, first.y * width, paint)
        } else {
            val path = Path()
            path.moveTo(first.x * width, first.y * width)
            stroke.points.drop(1).forEach { path.lineTo(it.x * width, it.y * width) }
            canvas.drawPath(path, paint)
        }
    }
}

suspend fun writeDrawing(file: File, strokes: List<Stroke>) = withContext(Dispatchers.IO) {
    val bitmap = Bitmap.createBitmap(DRAWING_WIDTH, DRAWING_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    renderStrokes(canvas, strokes, DRAWING_WIDTH.toFloat())
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bitmap.recycle()
}
