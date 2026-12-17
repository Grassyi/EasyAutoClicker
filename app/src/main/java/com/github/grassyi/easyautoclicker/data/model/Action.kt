package com.github.grassyi.easyautoclicker.data.model

import com.github.grassyi.easyautoclicker.R
import kotlin.random.Random

/**
 * 单个动作的完整配置。
 *
 * 坐标单位为 px，时长单位为 ms；所有字段独立，互不共享。
 * Gson 直接序列化该 data class，字段名保持 camelCase（见 Shared Knowledge #2）。
 */
data class Action(
    var id: Long = newActionId(),
    var type: ActionType = ActionType.SINGLE_CLICK,
    var centerX: Float = 0f,
    var centerY: Float = 0f,
    var rangeType: RangeType = RangeType.NONE,
    var radius: Float = 0f,
    var width: Float = 0f,
    var height: Float = 0f,
    var delayMs: Long = 1000L,
    var useRandomDelay: Boolean = false,
    var delayMinMs: Long = 1000L,
    var delayMaxMs: Long = 3000L,
    var clickDurationMs: Long = 100L,
    var swipeStartX: Float = 0f,
    var swipeStartY: Float = 0f,
    var swipeEndX: Float = 0f,
    var swipeEndY: Float = 0f,
    var swipeDurationMs: Long = 300L
)

/** 动作类型。 */
enum class ActionType {
    SINGLE_CLICK,
    RANDOM_CLICK,
    SWIPE
}

/** 落点范围类型。 */
enum class RangeType {
    NONE,
    CIRCLE,
    RECT
}

/**
 * 运行态快照，由 ClickerController 通过 StateFlow 对外发布。
 */
data class RunState(
    val running: Boolean = false,
    val currentIndex: Int = -1,
    val currentAction: Action? = null,
    val message: String? = null
)

/** 校验结果，错误文案由 ActionValidator 从 strings.xml 取得。 */
data class ValidationResult(
    val valid: Boolean = true,
    val errorMessage: String? = null
) {
    companion object {
        fun ok(): ValidationResult = ValidationResult(valid = true, errorMessage = null)
        fun error(message: String): ValidationResult = ValidationResult(valid = false, errorMessage = message)
    }
}

/** 生成一个新的动作 id，使用时间戳加随机扰动降低同一毫秒内冲突概率。 */
fun newActionId(): Long = System.currentTimeMillis() + Random.nextLong(0, 1000)

/** 动作类型的中文标签资源 id。 */
fun ActionType.labelResId(): Int = when (this) {
    ActionType.SINGLE_CLICK -> R.string.action_type_click
    ActionType.RANDOM_CLICK -> R.string.action_type_random
    ActionType.SWIPE -> R.string.action_type_swipe
}

/** 动作类型的图标资源 id。 */
fun ActionType.iconResId(): Int = when (this) {
    ActionType.SINGLE_CLICK -> R.drawable.ic_action_click
    ActionType.RANDOM_CLICK -> R.drawable.ic_action_random
    ActionType.SWIPE -> R.drawable.ic_action_swipe
}

/** 范围类型的中文标签资源 id。 */
fun RangeType.labelResId(): Int = when (this) {
    RangeType.NONE -> R.string.range_none
    RangeType.CIRCLE -> R.string.range_circle
    RangeType.RECT -> R.string.range_rect
}
