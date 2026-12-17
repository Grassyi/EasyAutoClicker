package com.github.grassyi.easyautoclicker.domain

import android.graphics.PointF
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.RangeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.hypot

/**
 * RandomPointGenerator 单元测试。
 *
 * 该类的 init 块读取 [android.content.res.Resources.getSystem]，且返回 android.graphics.PointF，
 * 属于 framework 依赖，因此使用 Robolectric 在 JVM 上提供真实的 Android 运行时。
 *
 * 官方兼容表中 Robolectric 4.13 仅支持 API 21~34，而本项目 targetSdk=35，
 * 因此显式把运行 SDK 固定为 API 34(UPSIDE_DOWN_CAKE)，避免 CI 因"Unsupported SDK 35"
 * 而失败；该固定只作用于测试，不影响生产代码。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class RandomPointGeneratorTest {

    private lateinit var generator: RandomPointGenerator

    @Before
    fun setUp() {
        generator = RandomPointGenerator()
        // 注入确定性的屏幕尺寸，避免依赖 Robolectric 的默认 displayMetrics。
        generator.setScreenSize(SCREEN_W, SCREEN_H)
    }

    // ---------- NONE: 精确点 ----------

    @Test
    fun `NONE range returns exact center point without perturbation`() {
        // Arrange
        val action = Action(centerX = 321.5f, centerY = 654.5f, rangeType = RangeType.NONE)

        // Act — 连续多次调用都应完全相同
        val first = generator.next(action)
        val second = generator.next(action)

        // Assert
        assertEquals(321.5f, first.x, 0f)
        assertEquals(654.5f, first.y, 0f)
        assertEquals(first.x, second.x, 0f)
        assertEquals(first.y, second.y, 0f)
    }

    // ---------- CIRCLE: 半径内 + 面积均匀 ----------

    @Test
    fun `circlePoint always stays within radius`() {
        // Arrange: 圆心远离屏幕边界，直接测 circlePoint 以避免 clamp 影响判断
        val cx = 500f
        val cy = 500f
        val radius = 200f

        // Act & Assert
        repeat(SAMPLE_COUNT) {
            val p: PointF = generator.circlePoint(cx, cy, radius)
            val distance = hypot((p.x - cx).toDouble(), (p.y - cy).toDouble())
            assertTrue(
                "圆形落点超出半径: d=$distance > R=$radius",
                distance <= radius.toDouble() + 0.01
            )
        }
    }

    @Test
    fun `circlePoint zero or negative radius degenerates to exact center`() {
        assertEquals(10f, generator.circlePoint(10f, 20f, 0f).x, 0f)
        assertEquals(20f, generator.circlePoint(10f, 20f, 0f).y, 0f)
        assertEquals(10f, generator.circlePoint(10f, 20f, -5f).x, 0f)
        assertEquals(20f, generator.circlePoint(10f, 20f, -5f).y, 0f)
    }

    @Test
    fun `circlePoint radius distribution is area-uniform, not center-biased`() {
        // 面积均匀 => P(r <= R/2) = (1/2)^2 = 0.25；
        // 若错误地按半径均匀采样则约为 0.5，因此该断言能区分两种实现。
        val cx = 500f
        val cy = 500f
        val radius = 200f
        var innerCount = 0
        var maxDistance = 0.0

        repeat(SAMPLE_COUNT) {
            val p = generator.circlePoint(cx, cy, radius)
            val d = hypot((p.x - cx).toDouble(), (p.y - cy).toDouble())
            if (d <= radius.toDouble() / 2.0) innerCount++
            if (d > maxDistance) maxDistance = d
        }

        val innerRatio = innerCount.toDouble() / SAMPLE_COUNT
        assertTrue(
            "圆形分布明显偏向中心: innerRatio=$innerRatio (面积均匀应≈0.25)",
            innerRatio in 0.21..0.29
        )
        // 同时确认确实有落点分布到外环，而非全部聚集在圆心附近。
        assertTrue("外环样本不足: innerRatio=$innerRatio", innerRatio < 0.35)
        assertTrue("最大距离异常: $maxDistance", maxDistance <= radius.toDouble() + 0.01)
    }

    // ---------- RECT: 宽高内 + 独立均匀 ----------

    @Test
    fun `rectPoint stays within width and height bounds`() {
        val cx = 500f
        val cy = 500f
        val width = 240f
        val height = 160f

        repeat(SAMPLE_COUNT) {
            val p = generator.rectPoint(cx, cy, width, height)
            assertTrue("X 越界: ${p.x}", p.x >= cx - width / 2f - EPSILON && p.x <= cx + width / 2f + EPSILON)
            assertTrue("Y 越界: ${p.y}", p.y >= cy - height / 2f - EPSILON && p.y <= cy + height / 2f + EPSILON)
        }
    }

    @Test
    fun `rectPoint x and y spread across the full rectangle`() {
        val cx = 500f
        val cy = 500f
        val width = 240f
        val height = 160f
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE

        repeat(SAMPLE_COUNT) {
            val p = generator.rectPoint(cx, cy, width, height)
            minX = minOf(minX, p.x); maxX = maxOf(maxX, p.x)
            minY = minOf(minY, p.y); maxY = maxOf(maxY, p.y)
        }

        assertTrue("X 未覆盖矩形宽度: ${maxX - minX}", (maxX - minX) > width * 0.95f)
        assertTrue("Y 未覆盖矩形高度: ${maxY - minY}", (maxY - minY) > height * 0.95f)
    }

    // ---------- clamp: 生成点被限制在屏幕尺寸内 ----------

    @Test
    fun `next clamps exact point into screen bounds`() {
        val action = Action(centerX = 9999f, centerY = -9999f, rangeType = RangeType.NONE)
        val p = generator.next(action)
        assertEquals(SCREEN_W.toFloat(), p.x, 0f)
        assertEquals(0f, p.y, 0f)
    }

    @Test
    fun `next clamps oversized circle points into screen bounds`() {
        // 半径远大于屏幕，产生大量超出边界的原始落点，验证全部被 clamp。
        val action = Action(
            centerX = (SCREEN_W / 2f),
            centerY = (SCREEN_H / 2f),
            rangeType = RangeType.CIRCLE,
            radius = 100_000f
        )
        repeat(SAMPLE_COUNT) {
            val p = generator.next(action)
            assertTrue("X 未被 clamp: ${p.x}", p.x in 0f..SCREEN_W.toFloat())
            assertTrue("Y 未被 clamp: ${p.y}", p.y in 0f..SCREEN_H.toFloat())
        }
    }

    @Test
    fun `setScreenSize ignores non-positive dimensions`() {
        generator.setScreenSize(0, -1)
        val action = Action(centerX = 9999f, centerY = -9999f, rangeType = RangeType.NONE)
        val p = generator.next(action)
        // 仍使用先前注入的 800x600，而不是被 0/-1 污染
        assertEquals(SCREEN_W.toFloat(), p.x, 0f)
        assertEquals(0f, p.y, 0f)
    }

    private companion object {
        const val SCREEN_W = 800
        const val SCREEN_H = 600
        const val SAMPLE_COUNT = 20_000
        const val EPSILON = 0.05f
    }
}
