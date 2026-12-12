// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await

@Suppress("DEPRECATION")
fun Context.screen(): Rect {
    val wm = getSystemService(WindowManager::class.java)
    if (Build.VERSION.SDK_INT >= 30) return wm.maximumWindowMetrics.bounds
    val dm = DisplayMetrics()
    wm.defaultDisplay.getRealMetrics(dm)
    return Rect(0, 0, dm.widthPixels, dm.heightPixels)
}

class ScreenCaptureController(private val c: Context, private val projection: MediaProjection, stop: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var display: VirtualDisplay? = null
    private var closed = false
    private var size: Pair<Int, Int>? = null
    private val callback = object : MediaProjection.Callback() {
        override fun onStop() { if (!closed) stop() }
        override fun onCapturedContentResize(width: Int, height: Int) { size = width to height }
    }
    init { projection.registerCallback(callback, handler) }

    suspend fun capture(area: Rect?, bounds: Rect): List<Segment> {
        delay(190)
        check(!closed && bounds == c.screen() && ScreenActivity.visible == 0)
        val width = bounds.width()
        val height = bounds.height()
        val density = c.resources.displayMetrics.densityDpi
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        val ready = CompletableDeferred<Unit>()
        reader.setOnImageAvailableListener({ ready.complete(Unit) }, handler)
        val crop = area ?: bounds
        val bitmap = try {
            // أندرويد 14 يسمح بإنشاء شاشة افتراضية واحدة فقط لكل موافقة.
            val existing = display
            if (existing == null) {
                display = projection.createVirtualDisplay("Disha", width, height, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, null)
            } else {
                existing.resize(width, height, density)
                existing.surface = reader.surface
            }
            withTimeout(4500) { ready.await() }
            check(bounds == c.screen() && ScreenActivity.visible == 0)
            if (Build.VERSION.SDK_INT >= 34) check(size == null || size == (width to height))
            display?.surface = null
            val image = checkNotNull(reader.acquireLatestImage())
            var captured: Bitmap? = null
            try {
                withContext(Dispatchers.Default) {
                    val plane = image.planes[0]
                    val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
                    try {
                        padded.copyPixelsFromBuffer(plane.buffer)
                        captured = Bitmap.createBitmap(padded, crop.left, crop.top, crop.width(), crop.height())
                    } finally { if (captured !== padded) padded.recycle() }
                }
                checkNotNull(captured)
            } catch (e: Throwable) { captured?.recycle(); throw e }
            finally { image.close() }
        } finally {
            runCatching { display?.surface = null }
            reader.setOnImageAvailableListener(null, null)
            reader.close()
        }
        return OcrEngine.read(bitmap, crop)
    }
    fun close() {
        closed = true
        projection.unregisterCallback(callback)
        runCatching { display?.release() }
        display = null
        runCatching { projection.stop() }
    }
}
object OcrEngine {
    suspend fun read(bitmap: Bitmap, crop: Rect): List<Segment> {
        // قد تظل مهمة ML Kit تستخدم الصورة بعد إلغاء الـ coroutine.
        val recognizer = try { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
            catch (e: Exception) { bitmap.recycle(); throw e }
        val task = try { recognizer.process(InputImage.fromBitmap(bitmap, 0)) }
            catch (e: Exception) { recognizer.close(); bitmap.recycle(); throw e }
        task.addOnCompleteListener { recognizer.close(); bitmap.recycle() }
        val result = task.await()
        return withContext(Dispatchers.Default) {
            fun Rect.box() = Box(left, top, width(), height()).screen(crop.left, crop.top, 1f)
            result.textBlocks.mapNotNull { block ->
                val box = block.boundingBox?.box() ?: return@mapNotNull null
                if (block.text.isBlank()) null else Segment(block.text, box, block.lines.mapNotNull { it.boundingBox?.box() })
            }.sortedWith(compareBy({ it.box?.y }, { it.box?.x }))
        }
    }
}
