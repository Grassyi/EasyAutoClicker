package com.github.grassyi.easyautoclicker.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.content.Context
import android.graphics.Path
import android.graphics.PointF
import android.os.Build
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.github.grassyi.easyautoclicker.AppContainer
import com.github.grassyi.easyautoclicker.EasyAutoClickerApp
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.RunState
import com.github.grassyi.easyautoclicker.notification.ClickerNotification

/**
 * 无障碍服务：手势派发的唯一执行者，同时承载取点覆盖层。
 *
 * 通知策略（覆盖架构文档的 startForeground 方案）：不使用 startForeground，
 * 仅在服务连接与任务运行时通过 NotificationManagerCompat.notify 发送 Ongoing 通知，
 * 停止/断开时 cancel，以规避 Android 14+ 前台服务类型要求。
 */
class EasyAutoClickerService : AccessibilityService() {

    private var overlay: PickPointOverlay? = null

    private lateinit var notifier: ClickerNotification

    private val container: AppContainer
        get() = (application as EasyAutoClickerApp).container

    override fun onServiceConnected() {
        super.onServiceConnected()
        notifier = container.notifier
        AccessibilityBridge.attach(this)
        notifier.createChannel()
        // 服务连接的瞬间即显示常驻通知（保留架构方法名，内部为 notify）。
        startForegroundNotification(container.controller.state.value)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // MVP 不读取任何窗口内容或事件（隐私：canRetrieveWindowContent=false）。
    }

    override fun onInterrupt() {
        container.controller.stop()
    }

    override fun onDestroy() {
        container.controller.stop()
        closePickPointOverlay()
        AccessibilityBridge.detach(this)
        super.onDestroy()
    }

    /** 发送/更新常驻通知。方法名沿用架构契约，内部不使用 startForeground。 */
    fun startForegroundNotification(state: RunState) {
        notifier.createChannel()
        notifier.show(ClickerNotification.NOTIFICATION_ID, notifier.build(state))
    }

    /** 取消常驻通知。 */
    fun stopForegroundNotification() {
        notifier.cancel(ClickerNotification.NOTIFICATION_ID)
    }

    /** 打开屏幕取点覆盖层，取到坐标后回调并自动关闭。 */
    fun openPickPointOverlay(action: Action, onPicked: (PointF) -> Unit) {
        closePickPointOverlay()
        val view = PickPointOverlay(this)
        view.show(this, action, onPicked)
        overlay = view
    }

    /** 关闭屏幕取点覆盖层。 */
    fun closePickPointOverlay() {
        overlay?.hide()
        overlay = null
    }

    /** 派发一个手势，返回 boolean 仅代表提交成功。 */
    fun dispatch(path: Path, durationMs: Long): Boolean {
        val gesture = GestureDescription.Builder()
            .addStroke(StrokeDescription(path, 0, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /** 读取当前屏幕像素宽高，供随机落点 clamp 使用。 */
    fun getScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = resources.displayMetrics
            metrics.widthPixels to metrics.heightPixels
        }
    }
}
