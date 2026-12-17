package com.github.grassyi.easyautoclicker.domain

import com.github.grassyi.easyautoclicker.data.model.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DelayCalculator 单元测试。
 *
 * 该类为纯 Kotlin 逻辑（仅依赖 kotlin.random.Random 与 Action 数据类），不触碰 Android framework，
 * 因此用普通 JUnit4 运行即可，无需 Robolectric。
 */
class DelayCalculatorTest {

    private val calculator = DelayCalculator()

    // ---------- 固定延时 ----------

    @Test
    fun `fixed delay is returned as-is`() {
        // Arrange
        val action = Action(delayMs = 1234L, useRandomDelay = false)

        // Act
        val result = calculator.computeDelay(action)

        // Assert
        assertEquals(1234L, result)
    }

    @Test
    fun `negative fixed delay is clamped to zero`() {
        val action = Action(delayMs = -50L, useRandomDelay = false)
        assertEquals(0L, calculator.computeDelay(action))
    }

    // ---------- 随机延时落在 [min,max] 含边界 ----------

    @Test
    fun `random delay always falls within inclusive min max range`() {
        val min = 3000L
        val max = 7000L
        val action = Action(useRandomDelay = true, delayMinMs = min, delayMaxMs = max)

        repeat(SAMPLE_COUNT) {
            val value = calculator.computeDelay(action)
            assertTrue("延时越界: $value 不在 [$min,$max]", value in min..max)
        }
    }

    @Test
    fun `random delay includes both boundaries`() {
        // 区间退化为单点时，必须精确返回该点，验证 max 是闭区间上界。
        val single = Action(useRandomDelay = true, delayMinMs = 5555L, delayMaxMs = 5555L)
        repeat(100) {
            assertEquals(5555L, calculator.computeDelay(single))
        }
    }

    @Test
    fun `random delay with width one hits both min and max`() {
        // 区间 [10, 11] 只有两个取值，多次采样应都能取到，直接证明含两端。
        val action = Action(useRandomDelay = true, delayMinMs = 10L, delayMaxMs = 11L)
        val seen = mutableSetOf<Long>()
        repeat(200) { seen.add(calculator.computeDelay(action)) }
        assertTrue("未覆盖区间两端: $seen", seen.containsAll(setOf(10L, 11L)))
    }

    // ---------- 非法区间回退且不越界 ----------

    @Test
    fun `min greater than max falls back to fixed delay`() {
        val action = Action(
            delayMs = 777L,
            useRandomDelay = true,
            delayMinMs = 5000L,
            delayMaxMs = 1000L
        )
        repeat(50) {
            assertEquals(
                "非法区间应回退到 delayMs",
                777L,
                calculator.computeDelay(action)
            )
        }
    }

    @Test
    fun `negative min falls back to fixed delay`() {
        val action = Action(
            delayMs = 888L,
            useRandomDelay = true,
            delayMinMs = -1L,
            delayMaxMs = 100L
        )
        repeat(50) { assertEquals(888L, calculator.computeDelay(action)) }
    }

    @Test
    fun `negative max falls back to fixed delay`() {
        val action = Action(
            delayMs = 999L,
            useRandomDelay = true,
            delayMinMs = 10L,
            delayMaxMs = -10L
        )
        repeat(50) { assertEquals(999L, calculator.computeDelay(action)) }
    }

    @Test
    fun `max at Long MAX VALUE does not overflow or crash`() {
        // 生产代码用 upperExclusive = MAX 避免 max+1 溢出，此处验证该分支不抛异常且不越界。
        val min = Long.MAX_VALUE - 2L
        val action = Action(useRandomDelay = true, delayMinMs = min, delayMaxMs = Long.MAX_VALUE)
        repeat(1000) {
            val value = calculator.computeDelay(action)
            assertTrue("溢出分支越界: $value", value in min until Long.MAX_VALUE)
        }
    }

    @Test
    fun `min equals Long MAX VALUE degenerates safely to that value`() {
        val action = Action(
            useRandomDelay = true,
            delayMinMs = Long.MAX_VALUE,
            delayMaxMs = Long.MAX_VALUE
        )
        assertEquals(Long.MAX_VALUE, calculator.computeDelay(action))
    }

    private companion object {
        const val SAMPLE_COUNT = 2_000
    }
}
