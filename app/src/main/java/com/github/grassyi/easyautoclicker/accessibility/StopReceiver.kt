package com.github.grassyi.easyautoclicker.accessibility

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.github.grassyi.easyautoclicker.EasyAutoClickerApp
import com.github.grassyi.easyautoclicker.notification.ClickerNotification

/**
 * 通知栏「停止」按钮的接收器。收到广播后调用唯一入口 controller.stop()。
 */
class StopReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ClickerNotification.ACTION_STOP) return
        val app = context.applicationContext as? EasyAutoClickerApp ?: return
        app.container.controller.stop()
    }
}
