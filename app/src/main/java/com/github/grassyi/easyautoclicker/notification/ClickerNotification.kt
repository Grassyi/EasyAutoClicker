package com.github.grassyi.easyautoclicker.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.github.grassyi.easyautoclicker.MainActivity
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.accessibility.StopReceiver
import com.github.grassyi.easyautoclicker.data.model.RunState
import com.github.grassyi.easyautoclicker.data.model.labelResId

/**
 * 常驻通知构建与发送。
 *
 * 注意：按主理人覆盖决定，本类不调用 startForeground/stopForeground，
 * 而是用 NotificationManagerCompat.notify/cancel 发送 Ongoing 通知，
 * 规避 targetSdk 35 下前台服务类型的额外要求。
 */
class ClickerNotification(private val context: Context) {

    /** 创建低重要性的通知渠道。 */
    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            NotificationManagerCompat.from(context).createNotificationChannel(channel)
        }
    }

    /** 构建常驻通知，含返回 App 与「停止」两个操作。 */
    fun build(state: RunState): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, StopReceiver::class.java).apply { action = ACTION_STOP }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = state.currentAction?.let { action ->
            context.getString(
                R.string.notification_content_action,
                state.currentIndex + 1,
                context.getString(action.type.labelResId())
            )
        } ?: context.getString(R.string.notification_content_running)

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openPendingIntent)
            .addAction(R.drawable.ic_stop, context.getString(R.string.notification_stop), stopPendingIntent)
            .build()
    }

    /** 发送/更新通知。Android 13+ 未授予通知权限时静默跳过，避免崩溃。 */
    fun show(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    /** 取消通知。 */
    fun cancel(id: Int) {
        NotificationManagerCompat.from(context).cancel(id)
    }

    companion object {
        const val CHANNEL_ID = "easy_autoclicker_running"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.github.grassyi.easyautoclicker.action.STOP"
    }
}
