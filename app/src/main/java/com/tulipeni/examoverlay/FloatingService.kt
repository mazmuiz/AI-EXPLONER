package com.tulipeni.examoverlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class FloatingView(
    private val context: Context,
    private val onScan: () -> Unit,
    private val onAutoToggle: (Boolean) -> Unit,
    private val onClose: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val root: View = LayoutInflater.from(context).inflate(R.layout.floating_overlay, null)
    private val params: WindowManager.LayoutParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = 40
        y = 180
    }

    private val answerText: TextView = root.findViewById(R.id.answerText)
    private val dragHandle: TextView = root.findViewById(R.id.dragHandle)
    private val captureBtn: Button = root.findViewById(R.id.captureBtn)
    private val autoBtn: Button = root.findViewById(R.id.autoBtn)
    private val minimizeBtn: Button = root.findViewById(R.id.minimizeBtn)
    private val closeBtn: Button = root.findViewById(R.id.closeBtn)
    private val stealthBtn: Button = root.findViewById(R.id.stealthBtn)
    
    private val mainLayout: LinearLayout = root.findViewById(R.id.mainLayout)
    private val stealthDot: Button = root.findViewById(R.id.stealthDot)

    private var minimized = false
    private var attached = false
    private var isAuto = false
    private var lastTapTime = 0L

    init {
        wireDrag()
        wireButtons()
    }

    fun show() {
        if (attached) return
        windowManager.addView(root, params)
        attached = true
    }

    fun hide() {
        if (!attached) return
        try { windowManager.removeView(root) } catch (_: Exception) {}
        attached = false
    }

    fun setVisible(visible: Boolean) {
        if (mainLayout.visibility == View.GONE) return // Don't override stealth mode
        root.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    fun setAnswer(text: String) { answerText.text = text }
    fun setStatus(text: String) { answerText.text = text }

    @SuppressLint("ClickableViewAccessibility")
    private fun wireDrag() {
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
                        if (attached) windowManager.updateViewLayout(root, params)
                        return true
                    }
                }
                return false
            }
        })
    }

    private fun wireButtons() {
        captureBtn.setOnClickListener { onScan() }
        closeBtn.setOnClickListener { onClose() }
        
        minimizeBtn.setOnClickListener {
            minimized = !minimized
            val visibility = if (minimized) View.GONE else View.VISIBLE
            answerText.visibility = visibility
            captureBtn.visibility = visibility
            autoBtn.visibility = visibility
            minimizeBtn.text = if (minimized) "+" else "Sembunyikan Menu"
        }

        autoBtn.setOnClickListener {
            isAuto = !isAuto
            autoBtn.text = if (isAuto) "[✎] Auto Jawab (ON)" else "[✎] Auto Jawab (OFF)"
            autoBtn.setBackgroundColor(if (isAuto) Color.parseColor("#4CAF50") else Color.parseColor("#00BCD4"))
            onAutoToggle(isAuto)
        }

        stealthBtn.setOnClickListener {
            mainLayout.visibility = View.GONE
            stealthDot.visibility = View.VISIBLE
        }

        stealthDot.setOnClickListener {
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastTapTime < 300) { // Double tap
                mainLayout.visibility = View.VISIBLE
                stealthDot.visibility = View.GONE
            }
            lastTapTime = currentTime
        }
    }
}
