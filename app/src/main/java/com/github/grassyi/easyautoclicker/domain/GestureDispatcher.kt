package com.github.grassyi.easyautoclicker.domain

import android.graphics.Path
import com.github.grassyi.easyautoclicker.accessibility.AccessibilityBridge

/**
 * 手势派发器，封装 AccessibilityService.dispatchGesture 的 Path 构造细节。
 *
 * 返回的 Boolean 仅表示「提交成功」，不代表手势已经执行完成。
 */
class GestureDispatcher {

    /**
     * 点击：Path 必须非零长度，因此使用 0.01px 的极短位移。
     */
    fun tap(x: Float, y: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x + 0.01f, y)
        }
        return dispatchGesture(path, durationMs)
    }

    /** 滑动：从起点到终点的直线 Path。 */
    fun swipe(sx: Float, sy: Float, ex: Float, ey: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        return dispatchGesture(path, durationMs)
    }

    /** 从 Bridge 取得当前 Service 并派发；服务不存在时返回 false。 */
    private fun dispatchGesture(path: Path, durationMs: Long): Boolean {
        val service = AccessibilityBridge.getService() ?: return false
        return service.dispatch(path, durationMs)
    }
}
