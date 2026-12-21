package com.aegis.shield.engine

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Offline OCR for text visible in screenshots. It does not classify image scenes. */
object ScreenOcrEngine {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var api: TessBaseAPI? = null
    private var initAttempted = false
    private val busy = AtomicBoolean(false)

    fun recognize(context: Context, bitmap: Bitmap, callback: (String) -> Unit) {
        // Never queue an unbounded line of old screenshots if OCR is slower than sampling.
        if (!busy.compareAndSet(false, true)) {
            bitmap.recycle()
            main.post { callback("") }
            return
        }
        worker.execute {
            val result = try {
                val engine = getEngine(context.applicationContext)
                if (engine == null) "" else {
                    engine.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT)
                    engine.setImage(bitmap)
                    engine.getUTF8Text().orEmpty()
                }
            } catch (_: Throwable) {
                ""
            } finally {
                try { api?.clear() } catch (_: Throwable) { }
                bitmap.recycle()
                busy.set(false)
            }
            main.post { callback(result) }
        }
    }

    private fun getEngine(context: Context): TessBaseAPI? {
        api?.let { return it }
        if (initAttempted) return null
        initAttempted = true
        val sourceFiles = context.assets.list("tessdata") ?: return null
        if (!sourceFiles.contains("fas.traineddata") || !sourceFiles.contains("eng.traineddata")) return null

        val base = File(context.filesDir, "grag-ocr")
        val dataDir = File(base, "tessdata")
        if (!dataDir.exists() && !dataDir.mkdirs()) return null
        for (name in listOf("fas.traineddata", "eng.traineddata")) {
            val target = File(dataDir, name)
            if (!target.exists() || target.length() == 0L) {
                context.assets.open("tessdata/$name").use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
            }
        }
        val candidate = TessBaseAPI()
        if (!candidate.init(base.absolutePath, "fas+eng", TessBaseAPI.OEM_LSTM_ONLY)) {
            candidate.recycle()
            return null
        }
        api = candidate
        return candidate
    }
}
