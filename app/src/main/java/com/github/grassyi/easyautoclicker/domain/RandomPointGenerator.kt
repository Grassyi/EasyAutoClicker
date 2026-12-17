package com.github.grassyi.easyautoclicker.domain

import android.content.res.Resources
import android.graphics.PointF
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.RangeType
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 随机落点生成器。
 *
 * 圆形使用 r = R * sqrt(u)、θ = 2π * v 保证面积均匀；矩形 x/y 独立均匀。
 * 生成结果被 clamp 到当前屏幕宽高范围内。屏幕尺寸由 Controller 在任务启动时注入。
 */
class RandomPointGenerator {

    private var screenWidth: Int = 1
    private var screenHeight: Int = 1

    init {
        val metrics = Resources.getSystem().displayMetrics
        screenWidth = metrics.widthPixels.coerceAtLeast(1)
        screenHeight = metrics.heightPixels.coerceAtLeast(1)
    }

    /** 注入当前屏幕像素尺寸，供 clamp 使用。 */
    fun setScreenSize(width: Int, height: Int) {
        if (width > 0) screenWidth = width
        if (height > 0) screenHeight = height
    }

    /** 按动作的范围配置生成落点。 */
    fun next(action: Action): PointF {
        val point = when (action.rangeType) {
            RangeType.NONE -> exactPoint(action.centerX, action.centerY)
            RangeType.CIRCLE -> circlePoint(action.centerX, action.centerY, action.radius)
            RangeType.RECT -> rectPoint(action.centerX, action.centerY, action.width, action.height)
        }
        point.x = point.x.coerceIn(0f, screenWidth.toFloat())
        point.y = point.y.coerceIn(0f, screenHeight.toFloat())
        return point
    }

    /** 面积均匀的圆形取点：r = R * sqrt(u1)，θ = 2π * u2。 */
    fun circlePoint(cx: Float, cy: Float, r: Float): PointF {
        if (r <= 0f) return PointF(cx, cy)
        val radius = r * sqrt(Random.nextDouble())
        val theta = 2.0 * Math.PI * Random.nextDouble()
        return PointF(
            (cx + radius * cos(theta)).toFloat(),
            (cy + radius * sin(theta)).toFloat()
        )
    }

    /** 矩形取点：x、y 各自在中心两侧独立均匀。 */
    fun rectPoint(cx: Float, cy: Float, w: Float, h: Float): PointF {
        val dx = (Random.nextDouble() - 0.5) * w
        val dy = (Random.nextDouble() - 0.5) * h
        return PointF((cx + dx).toFloat(), (cy + dy).toFloat())
    }

    /** 精确点：不做随机扰动。 */
    fun exactPoint(cx: Float, cy: Float): PointF = PointF(cx, cy)
}
