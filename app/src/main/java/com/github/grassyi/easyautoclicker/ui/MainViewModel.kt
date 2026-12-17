package com.github.grassyi.easyautoclicker.ui

import androidx.lifecycle.ViewModel
import com.github.grassyi.easyautoclicker.accessibility.AccessibilityBridge
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.ActionType
import com.github.grassyi.easyautoclicker.data.model.RunState
import com.github.grassyi.easyautoclicker.data.repository.ActionRepository
import com.github.grassyi.easyautoclicker.domain.ClickerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 主界面 ViewModel：动作列表增删改排序 + 全局启动/停止。
 *
 * UI 事件一律经由此处，不直接操作 Repository 或 Controller（除只读观察）。
 */
class MainViewModel(
    private val repository: ActionRepository,
    private val controller: ClickerController
) : ViewModel() {

    val actions: StateFlow<List<Action>> = repository.actions

    val runState: StateFlow<RunState> = controller.state

    private val _accessibilityEnabled = MutableStateFlow(AccessibilityBridge.isConnected())
    val accessibilityEnabled: StateFlow<Boolean> = _accessibilityEnabled.asStateFlow()

    /** 从系统设置返回时重新查询无障碍服务连接状态。 */
    fun refreshAccessibility() {
        _accessibilityEnabled.value = AccessibilityBridge.isConnected()
    }

    /** 新增一个默认动作，返回其 id 供编辑页使用。 */
    fun addAction(type: ActionType): Long {
        val action = Action(type = type)
        repository.upsert(action)
        return action.id
    }

    /** 更新一个动作。 */
    fun updateAction(action: Action) {
        repository.upsert(action)
    }

    /** 删除一个动作。 */
    fun deleteAction(id: Long) {
        repository.delete(id)
    }

    /** 按 delta 移动动作位置（负数为上移，正数为下移）。 */
    fun moveAction(id: Long, delta: Int) {
        val current = repository.actions.value.toMutableList()
        val from = current.indexOfFirst { it.id == id }
        if (from < 0) return
        val target = from + delta
        if (target !in current.indices) return
        val moved = current.removeAt(from)
        current.add(target, moved)
        repository.saveActions(current)
    }

    /** 启动任务。 */
    fun start(): Boolean = controller.start()

    /** 停止任务。 */
    fun stop() {
        controller.stop()
    }
}
