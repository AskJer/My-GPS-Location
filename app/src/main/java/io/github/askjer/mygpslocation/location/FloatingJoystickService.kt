package io.github.askjer.mygpslocation.location

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * System-wide draggable mini-joystick overlay (optional SYSTEM_ALERT_WINDOW permission)
 * allowing users to steer mock GPS movement while viewing other apps.
 */
class FloatingJoystickService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var presetIndex = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        scope.launch {
            MockLocationStateHolder.state.collect { state ->
                if (!state.isMocking && overlayView != null) {
                    stopSelf()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (overlayView == null) {
            attachOverlay()
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlay() {
        val density = resources.displayMetrics.density
        fun dp(value: Float): Int = (value * density).toInt()

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16f)
            y = dp(160f)
        }
        layoutParams = params

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10f), dp(8f), dp(10f), dp(10f))
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 18, 25, 30))
                cornerRadius = dp(18f).toFloat()
                setStroke(dp(1f), Color.argb(110, 127, 208, 236))
            }
            elevation = dp(8f).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val dragHandle = TextView(this).apply {
            text = "≡"
            setTextColor(Color.parseColor("#C2E8F8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(4f), dp(2f), dp(6f), dp(2f))
        }

        val speedButton = TextView(this).apply {
            text = currentPreset().label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B5F7A"))
                cornerRadius = dp(10f).toFloat()
            }
            setOnClickListener {
                presetIndex = (presetIndex + 1) % MovementSpeedPreset.entries.size
                val preset = currentPreset()
                text = preset.label
                val cur = MockMotionController.getJoystickInput()
                MockMotionController.updateJoystick(cur.east, cur.north, preset.speedMps)
            }
        }

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        val closeButton = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#FFB4AB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(8f), dp(2f), dp(4f), dp(2f))
            setOnClickListener {
                MockMotionController.resetJoystick()
                stopSelf()
            }
        }

        // Drag the entire overlay window by dragging the header bar.
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        dragHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    try {
                        windowManager.updateViewLayout(root, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                else -> false
            }
        }

        header.addView(dragHandle)
        header.addView(speedButton)
        header.addView(spacer)
        header.addView(closeButton)

        val padView = OverlayJoystickPadView(this) { east, north ->
            MockMotionController.updateJoystick(east, north, currentPreset().speedMps)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(116f), dp(116f)).apply {
                topMargin = dp(6f)
            }
        }

        root.addView(header)
        root.addView(padView)

        try {
            windowManager.addView(root, params)
            overlayView = root
            _isRunning.value = true
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun currentPreset(): MovementSpeedPreset = MovementSpeedPreset.entries[presetIndex]

    override fun onDestroy() {
        MockMotionController.resetJoystick()
        overlayView?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        _isRunning.value = false
        scope.cancel()
        super.onDestroy()
    }

    private class OverlayJoystickPadView(
        context: Context,
        private val onVectorChanged: (east: Float, north: Float) -> Unit
    ) : View(context) {
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 65, 72, 77)
            style = Paint.Style.FILL
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(160, 127, 208, 236)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8DD5B7")
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B5F7A")
            style = Paint.Style.FILL
        }
        private val knobActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D6B52")
            style = Paint.Style.FILL
        }
        private val knobStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7FD0EC")
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }

        private var offsetX = 0f
        private var offsetY = 0f
        private var isDragging = false

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val outerR = minOf(cx, cy) - 8f
            val knobR = outerR * 0.36f

            canvas.drawCircle(cx, cy, outerR, trackPaint)
            canvas.drawCircle(cx, cy, outerR, ringPaint)
            canvas.drawText("N", cx, cy - outerR + 24f, labelPaint)

            val kx = cx + offsetX
            val ky = cy + offsetY
            if (isDragging) {
                canvas.drawLine(cx, cy, kx, ky, rayPaint)
            }
            canvas.drawCircle(kx, ky, knobR, if (isDragging) knobActivePaint else knobPaint)
            canvas.drawCircle(kx, ky, knobR, knobStrokePaint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val cx = width / 2f
            val cy = height / 2f
            val maxR = (minOf(cx, cy) - 24f).coerceAtLeast(20f)

            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    isDragging = true
                    var dx = event.x - cx
                    var dy = event.y - cy
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (dist > maxR && dist > 0f) {
                        dx = dx / dist * maxR
                        dy = dy / dist * maxR
                    }
                    offsetX = dx
                    offsetY = dy
                    onVectorChanged((dx / maxR).coerceIn(-1f, 1f), (-dy / maxR).coerceIn(-1f, 1f))
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    offsetX = 0f
                    offsetY = 0f
                    onVectorChanged(0f, 0f)
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    companion object {
        private const val ACTION_START = "io.github.askjer.mygpslocation.action.FLOATING_START"
        private const val ACTION_STOP = "io.github.askjer.mygpslocation.action.FLOATING_STOP"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

        fun createOverlayPermissionIntent(context: Context): Intent {
            return Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        fun start(context: Context) {
            val intent = Intent(context, FloatingJoystickService::class.java).apply {
                action = ACTION_START
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingJoystickService::class.java))
        }
    }
}
