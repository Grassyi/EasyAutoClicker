package com.github.grassyi.easyautoclicker.accessibility

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.Rect
import android.os.Build
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.RangeType

/**
 * 屏幕取点覆盖层。
 *
 * 必须从无障碍服务自身的 WindowManager 以 TYPE_ACCESSIBILITY_OVERLAY 添加，
 * 无需 SYSTEM_ALERT_WINDOW 权限；从 Activity 添加会因 token 不匹配抛 BadTokenException。
 * onTouchEvent 读取的 event.x/y 即为屏幕像素坐标，与 dispatchGesture 坐标系一致。
 */
class PickPointOverlay(context: Context) : View(context) {

    private var windowManager: WindowManager? = null
    private var draft: Action = Action()
    private var onPicked: ((PointF) -> Unit)? = null
    private var attached = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    /** 显示覆盖层。 */
    @SuppressLint("WrongConstant")
    fun show(service: EasyAutoClickerService, action: Action, callback: (PointF) -> Unit) {
        draft = action
        onPicked = callback

        val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        )

        isFocusable = true
        isFocusableInTouchMode = true
        // 故意不设置 FLAG_NOT_TOUCHABLE，否则收不到触摸。

        wm.addView(this, params)
        attached = true

        // 排除边缘返回手势区域，避免误触导致覆盖层被系统关闭。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val w = resources.displayMetrics.widthPixels
            val h = resources.displayMetrics.heightPixels
            systemGestureExclusionRects = listOf(
                Rect(0, 0, 24, h),
                Rect(w - 24, 0, w, h)
            )
        }
        requestFocus()
        invalidate()
    }

    /** 移除覆盖层。 */
    fun hide() {
        if (attached) {
            try {
                windowManager?.removeView(this)
            } catch (e: IllegalArgumentException) {
                // 视图已被系统移除，忽略。
            }
            attached = false
        }
        onPicked = null
        windowManager = null
    }

    /** 范围参数变化时刷新预览。 */
    fun updateRange(action: Action) {
        draft = action
        invalidate()
    }

    /** 捕获触摸坐标，回写草稿并回调。 */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_UP -> {
                val point = PointF(event.x, event.y)
                draft = draft.copy(centerX = point.x, centerY = point.y)
                onPicked?.invoke(point)
                hide()
            }
            MotionEvent.ACTION_CANCEL -> {
                hide()
            }
        }
        return true
    }

    /** 返回键取消取点。 */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) {
                onPicked = null
                hide()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** 用带 alpha 的 Paint 绘制半透明范围预览，半径语义与落点计算同源。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = draft.centerX
        val cy = draft.centerY
        fillPaint.color = context.getColor(R.color.range_preview)
        strokePaint.color = context.getColor(R.color.range_stroke)

        when (draft.rangeType) {
            RangeType.NONE -> {
                canvas.drawCircle(cx, cy, 24f, fillPaint)
                canvas.drawCircle(cx, cy, 24f, strokePaint)
            }
            RangeType.CIRCLE -> {
                canvas.drawCircle(cx, cy, draft.radius, fillPaint)
                canvas.drawCircle(cx, cy, draft.radius, strokePaint)
                canvas.drawCircle(cx, cy, 12f, strokePaint)
            }
            RangeType.RECT -> {
                val left = cx - draft.width / 2f
                val top = cy - draft.height / 2f
                val right = cx + draft.width / 2f
                val bottom = cy + draft.height / 2f
                canvas.drawRect(left, top, right, bottom, fillPaint)
                canvas.drawRect(left, top, right, bottom, strokePaint)
            }
        }
    }
}
