package com.tulipeni.examoverlay

import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.*
import android.widget.Button
import android.widget.TextView
import kotlinx.coroutines.*

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: View
    private lateinit var answerText: TextView
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("examoverlay", MODE_PRIVATE)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_overlay, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 50
        params.y = 200

        windowManager.addView(floatingView, params)

        answerText = floatingView.findViewById(R.id.answerText)
        val dragHandle = floatingView.findViewById<TextView>(R.id.dragHandle)
        val captureBtn = floatingView.findViewById<Button>(R.id.captureBtn)
        val closeBtn = floatingView.findViewById<Button>(R.id.closeBtn)

        dragHandle.setOnTouchListener(object : View.OnTouchListener {
            private var initX = 0
            private var initY = 0
            private var touchX = 0f
            private var touchY = 0f

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initX = params.x
                        initY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initX + (event.rawX - touchX).toInt()
                        params.y = initY + (event.rawY - touchY).toInt()
                        windowManager.updateViewLayout(floatingView, params)
                        return true
                    }
                }
                return false
            }
        })

        captureBtn.setOnClickListener { runScan() }
        closeBtn.setOnClickListener { stopSelf() }
    }

    private fun runScan() {
        answerText.text = "Scanning..."
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                ScreenCaptureService.instance?.captureScreen()
            }
            if (bitmap == null) {
                answerText.text = "Capture gagal. Pastikan izin screen capture aktif."
                return@launch
            }
            val cropped = cropCenter(bitmap)
            val text = OcrHelper.extractText(cropped)
            if (text.isBlank()) {
                answerText.text = "Tidak ada teks terdeteksi."
                return@launch
            }
            answerText.text = "Menganalisis..."
            val answer = AiClient.answer(
                prefs.getString("apiKey", "") ?: "",
                prefs.getString("apiBase", "https://api.openai.com/v1") ?: "",
                prefs.getString("model", "gpt-4o-mini") ?: "",
                text
            )
            answerText.text = answer
        }
    }

    private fun cropCenter(src: android.graphics.Bitmap): android.graphics.Bitmap {
        val w = src.width
        val h = src.height
        val cw = (w * 0.9).toInt()
        val ch = (h * 0.7).toInt()
        val x = (w - cw) / 2
        val y = (h - ch) / 2
        return android.graphics.Bitmap.createBitmap(src, x, y, cw, ch)
    }

    override fun onDestroy() {
        scope.cancel()
        if (::floatingView.isInitialized) {
            try { windowManager.removeView(floatingView) } catch (_: Exception) {}
        }
        super.onDestroy()
    }
}