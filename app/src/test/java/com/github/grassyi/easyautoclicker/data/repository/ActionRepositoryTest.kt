package com.github.grassyi.easyautoclicker.data.repository

import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.ActionType
import com.github.grassyi.easyautoclicker.data.model.RangeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * ActionRepository 持久化单元测试。
 *
 * 验证 Gson + SharedPreferences(key = actions_json) 的往返序列化、按 id 增删改（参数独立性）
 * 以及损坏数据容错，对应 AC-09 配置持久化与 AC-06 每动作参数独立。
 *
 * Robolectric 4.13 仅支持 API 21~34，而项目 targetSdk=35，故显式固定运行 SDK 为 34。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class ActionRepositoryTest {

    private lateinit var repository: ActionRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        // 每个测试清空持久化数据，保证测试相互独立、可重复。
        context.getSharedPreferences(ActionRepository.PREF_NAME, 0)
            .edit()
            .clear()
            .commit()
        repository = ActionRepository(context)
        assertEquals("actions_json", ActionRepository.KEY_ACTIONS_JSON)
    }

    @Test
    fun `saveActions then loadActions restores full action fields`() {
        // Arrange
        val original = Action(
            id = 42L,
            type = ActionType.RANDOM_CLICK,
            centerX = 111.5f, centerY = 222.5f,
            rangeType = RangeType.CIRCLE, radius = 80f,
            delayMs = 1500L, useRandomDelay = true,
            delayMinMs = 1000L, delayMaxMs = 4000L,
            clickDurationMs = 120L, swipeDurationMs = 350L
        )

        // Act
        repository.saveActions(listOf(original))
        val freshRepository = ActionRepository(RuntimeEnvironment.getApplication())

        // Assert
        val restored = freshRepository.loadActions()
        assertEquals(1, restored.size)
        val a = restored[0]
        assertEquals(42L, a.id)
        assertEquals(ActionType.RANDOM_CLICK, a.type)
        assertEquals(111.5f, a.centerX, 0f)
        assertEquals(222.5f, a.centerY, 0f)
        assertEquals(RangeType.CIRCLE, a.rangeType)
        assertEquals(80f, a.radius, 0f)
        assertEquals(1500L, a.delayMs)
        assertTrue(a.useRandomDelay)
        assertEquals(1000L, a.delayMinMs)
        assertEquals(4000L, a.delayMaxMs)
        assertEquals(120L, a.clickDurationMs)
        assertEquals(350L, a.swipeDurationMs)
    }

    @Test
    fun `upsert updates by id without touching other actions`() {
        // Arrange
        val a = Action(id = 1L, centerX = 10f, delayMs = 100L)
        val b = Action(id = 2L, centerX = 20f, delayMs = 200L)
        repository.saveActions(listOf(a, b))

        // Act — 只修改 a，保持 b 不变
        repository.upsert(a.copy(centerX = 99f, delayMs = 999L))

        // Assert
        val actions = repository.actions.value
        assertEquals(2, actions.size)
        assertEquals(99f, actions.first { it.id == 1L }.centerX, 0f)
        assertEquals(999L, actions.first { it.id == 1L }.delayMs)
        assertEquals(20f, actions.first { it.id == 2L }.centerX, 0f)
        assertEquals(200L, actions.first { it.id == 2L }.delayMs)
    }

    @Test
    fun `delete removes only the matching id and clear empties all`() {
        val a = Action(id = 1L)
        val b = Action(id = 2L)
        repository.saveActions(listOf(a, b))

        repository.delete(1L)
        assertEquals(listOf(2L), repository.actions.value.map { it.id })

        repository.clear()
        assertTrue(repository.actions.value.isEmpty())
    }

    @Test
    fun `corrupted json is tolerated as empty list`() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences(ActionRepository.PREF_NAME, 0)
            .edit()
            .putString(ActionRepository.KEY_ACTIONS_JSON, "{not valid json")
            .commit()

        val freshRepository = ActionRepository(RuntimeEnvironment.getApplication())
        assertTrue(freshRepository.loadActions().isEmpty())
    }
}
