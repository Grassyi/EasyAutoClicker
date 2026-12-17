package com.github.grassyi.easyautoclicker.data.validator

import android.content.Context
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.ActionType
import com.github.grassyi.easyautoclicker.data.model.RangeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * ActionValidator 单元测试。
 *
 * 校验器通过 Context.getString(R.string...) 产出中文错误文案，依赖真实资源，
 * 因此使用 Robolectric 加载应用资源。Robolectric 4.13 仅支持 API 21~34，
 * 而项目 targetSdk=35，故显式固定运行 SDK 为 34，避免"Unsupported SDK 35"失败。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class ActionValidatorTest {

    private lateinit var validator: ActionValidator
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        validator = ActionValidator(context)
    }

    // ---------- 合法参数通过 ----------

    @Test
    fun `default action passes validation`() {
        // Arrange & Act
        val result = validator.validate(Action())

        // Assert
        assertTrue("默认动作应合法: ${result.errorMessage}", result.valid)
        assertNull(result.errorMessage)
    }

    @Test
    fun `fully configured valid actions pass validation`() {
        val circleClick = Action(
            type = ActionType.RANDOM_CLICK,
            centerX = 300f, centerY = 400f,
            rangeType = RangeType.CIRCLE, radius = 120f,
            delayMs = 1000L, useRandomDelay = true,
            delayMinMs = 1000L, delayMaxMs = 3000L,
            clickDurationMs = 100L, swipeDurationMs = 300L
        )
        val rectClick = circleClick.copy(rangeType = RangeType.RECT, radius = 0f, width = 200f, height = 100f)
        val swipe = Action(
            type = ActionType.SWIPE,
            swipeStartX = 10f, swipeStartY = 20f,
            swipeEndX = 300f, swipeEndY = 400f,
            swipeDurationMs = 300L
        )

        assertTrue(validator.validate(circleClick).valid)
        assertTrue(validator.validate(rectClick).valid)
        assertTrue(validator.validate(swipe).valid)
    }

    // ---------- 非法参数被拒绝且给出中文错误 ----------

    @Test
    fun `negative coordinate is rejected with Chinese error`() {
        assertInvalid(
            Action(centerX = -1f, centerY = 10f),
            R.string.error_coordinate_negative
        )
        assertInvalid(
            Action(centerX = 10f, centerY = -1f),
            R.string.error_coordinate_negative
        )
    }

    @Test
    fun `negative radius is rejected with Chinese error`() {
        assertInvalid(
            Action(rangeType = RangeType.CIRCLE, radius = -5f),
            R.string.error_radius_negative
        )
    }

    @Test
    fun `negative rect width or height is rejected with Chinese error`() {
        assertInvalid(
            Action(rangeType = RangeType.RECT, width = -1f, height = 100f),
            R.string.error_size_negative
        )
        assertInvalid(
            Action(rangeType = RangeType.RECT, width = 100f, height = -1f),
            R.string.error_size_negative
        )
    }

    @Test
    fun `random delay min greater than max is rejected with Chinese error`() {
        assertInvalid(
            Action(useRandomDelay = true, delayMinMs = 5000L, delayMaxMs = 1000L),
            R.string.error_delay_range
        )
    }

    @Test
    fun `negative random delay bounds are rejected with Chinese error`() {
        assertInvalid(
            Action(useRandomDelay = true, delayMinMs = -1L, delayMaxMs = 1000L),
            R.string.error_delay_negative
        )
        assertInvalid(
            Action(useRandomDelay = true, delayMinMs = 10L, delayMaxMs = -1L),
            R.string.error_delay_negative
        )
    }

    @Test
    fun `negative fixed delay is rejected with Chinese error`() {
        assertInvalid(Action(delayMs = -1L), R.string.error_delay_negative)
    }

    @Test
    fun `swipe duration less or equal zero is rejected with Chinese error`() {
        assertInvalid(Action(type = ActionType.SWIPE, swipeDurationMs = 0L), R.string.error_duration_positive)
        assertInvalid(Action(type = ActionType.SWIPE, swipeDurationMs = -100L), R.string.error_duration_positive)
    }

    @Test
    fun `click duration less or equal zero is rejected with Chinese error`() {
        assertInvalid(Action(clickDurationMs = 0L), R.string.error_duration_positive)
        assertInvalid(Action(clickDurationMs = -5L), R.string.error_duration_positive)
    }

    @Test
    fun `negative swipe coordinates are rejected with Chinese error`() {
        assertInvalid(
            Action(type = ActionType.SWIPE, swipeStartX = -1f),
            R.string.error_swipe_end
        )
        assertInvalid(
            Action(type = ActionType.SWIPE, swipeEndX = -1f),
            R.string.error_swipe_end
        )
    }

    /** 校验失败、错误文案等于 strings.xml 中的中文，并确认文案确实含中文字符。 */
    private fun assertInvalid(action: Action, expectedMessageResId: Int) {
        val result = validator.validate(action)
        assertFalse("非法动作应被拒绝: $action", result.valid)
        val expected = context.getString(expectedMessageResId)
        assertNotNull(result.errorMessage)
        assertEquals(expected, result.errorMessage)
        assertTrue(
            "错误文案应为中文非空文本: ${result.errorMessage}",
            result.errorMessage!!.isNotBlank() && result.errorMessage!!.any { it.code > 0x7F }
        )
    }
}
