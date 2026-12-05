package com.tulipeni.examoverlay

import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.IBinder
import kotlinx.coroutines.*

class OverlayService : Service() {

    private lateinit var floatingView: FloatingView
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var autoScanJob: Job? = null
    private var isScanning = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("examoverlay", MODE_PRIVATE)

        floatingView = FloatingView(
            context = this,
            onScan = { runScan() },
            onAutoToggle = { enabled: Boolean -> toggleAutoScan(enabled) },
            onClose = { stopSelf() }
        )
        floatingView.show()
    }

    private fun toggleAutoScan(enabled: Boolean) {
        if (enabled) {
            autoScanJob = scope.launch {
                while (isActive) {
                    delay(6000) // Jeda 6 detik antar scan
                    runScan()
                }
            }
        } else {
            autoScanJob?.cancel()
        }
    }

    private fun runScan() {
        if (isScanning) return
        isScanning = true
        
        floatingView.setStatus("Scanning layar...")
        scope.launch {
            floatingView.setVisible(false)
            delay(150)
            val bitmap: Bitmap? = withContext(Dispatchers.IO) {
                ScreenCaptureService.instance?.captureScreen()
            }
            floatingView.setVisible(true)

            if (bitmap == null) {
                floatingView.setStatus("Capture gagal. Cek izin screen capture.")
                isScanning = false
                return@launch
            }

            val cropped = cropCenter(bitmap)
            val text = OcrHelper.extractText(cropped)
            if (text.isBlank()) {
                floatingView.setStatus("Tidak ada teks terbaca.")
                isScanning = false
                return@launch
            }

            floatingView.setStatus("Menganalisis...\n\n[teks]\n$text")
            val answer = AiClient.answer(
                prefs.getString("apiKey", "") ?: "",
                prefs.getString("apiBase", "https://api.openai.com/v1") ?: "",
                prefs.getString("model", "gpt-4o-mini") ?: "",
                text
            )
            floatingView.setAnswer(answer)
            isScanning = false
        }
    }

    private fun cropCenter(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val cw = (w * 0.9).toInt()
        val ch = (h * 0.72).toInt()
        val x = (w - cw) / 2
        val y = (h - ch) / 2
        return Bitmap.createBitmap(src, x, y, cw, ch)
    }

    override fun onDestroy() {
        scope.cancel()
        floatingView.hide()
        super.onDestroy()
    }
}
