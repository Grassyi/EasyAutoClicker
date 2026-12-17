package com.github.grassyi.easyautoclicker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.ActionType
import com.github.grassyi.easyautoclicker.data.model.RangeType
import com.github.grassyi.easyautoclicker.data.model.ValidationResult
import com.github.grassyi.easyautoclicker.data.repository.ActionRepository
import com.github.grassyi.easyautoclicker.data.validator.ActionValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 动作编辑页 ViewModel：维护草稿、实时校验并保存。
 */
class ActionEditorViewModel(
    private val repository: ActionRepository,
    private val validator: ActionValidator
) : ViewModel() {

    private val _draft = MutableStateFlow(Action())
    val draft: MutableStateFlow<Action> = _draft

    val validation: StateFlow<ValidationResult> = _draft
        .map { validator.validate(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = validator.validate(Action())
        )

    /** 加载已有动作到草稿；id 不存在时保留默认草稿。 */
    fun load(id: Long) {
        repository.actions.value.firstOrNull { it.id == id }?.let { found ->
            _draft.value = found.copy()
        }
    }

    /** 设置动作类型。 */
    fun setType(type: ActionType) {
        _draft.value = _draft.value.copy(type = type)
    }

    /** 设置中心点（点击 / 随机点击使用）。 */
    fun setCenter(x: Float, y: Float) {
        _draft.value = _draft.value.copy(centerX = x, centerY = y)
    }

    /** 设置滑动起点。 */
    fun setStart(x: Float, y: Float) {
        _draft.value = _draft.value.copy(swipeStartX = x, swipeStartY = y)
    }

    /** 设置滑动终点。 */
    fun setEnd(x: Float, y: Float) {
        _draft.value = _draft.value.copy(swipeEndX = x, swipeEndY = y)
    }

    /**
     * 设置范围。first 为圆形半径或矩形宽度，second 为矩形高度。
     * 半径/尺寸字段始终与预览、落点计算使用同一来源。
     */
    fun setRange(rangeType: RangeType, first: Float, second: Float) {
        _draft.value = _draft.value.copy(
            rangeType = rangeType,
            radius = first,
            width = first,
            height = second
        )
    }

    /** 设置固定延时。 */
    fun setFixedDelay(delayMs: Long) {
        _draft.value = _draft.value.copy(delayMs = delayMs.coerceAtLeast(0L))
    }

    /** 设置随机延时开关与区间。 */
    fun setDelay(useRandom: Boolean, minMs: Long, maxMs: Long) {
        _draft.value = _draft.value.copy(
            useRandomDelay = useRandom,
            delayMinMs = minMs.coerceAtLeast(0L),
            delayMaxMs = maxMs.coerceAtLeast(0L)
        )
    }

    /** 设置点击时长与滑动时长。 */
    fun setDurations(clickMs: Long, swipeMs: Long) {
        _draft.value = _draft.value.copy(
            clickDurationMs = clickMs.coerceAtLeast(1L),
            swipeDurationMs = swipeMs.coerceAtLeast(1L)
        )
    }

    /** 校验并保存草稿，成功返回 true。 */
    fun save(): Boolean {
        if (!validator.validate(_draft.value).valid) return false
        repository.upsert(_draft.value)
        return true
    }
}
