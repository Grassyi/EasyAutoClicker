package com.github.grassyi.easyautoclicker.data.repository

import android.content.Context
import com.google.gson.Gson
import com.github.grassyi.easyautoclicker.data.model.Action
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 动作序列持久化仓库。
 *
 * 使用 SharedPreferences + Gson 保存 List&lt;Action&gt; 的 JSON 数组，并在内存中
 * 维护一份 StateFlow 缓存，UI 只读订阅。
 */
class ActionRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _actions = MutableStateFlow<List<Action>>(emptyList())
    val actions: StateFlow<List<Action>> = _actions.asStateFlow()

    init {
        loadActions()
    }

    /** 从磁盘读取动作列表；数据损坏时以空列表容错。 */
    fun loadActions(): List<Action> {
        val json = prefs.getString(KEY_ACTIONS_JSON, null)
        val loaded: List<Action> = if (json.isNullOrBlank()) {
            emptyList()
        } else {
            try {
                gson.fromJson(json, Array<Action>::class.java)?.toList() ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        }
        _actions.value = loaded
        return loaded
    }

    /** 全量覆盖保存动作列表。 */
    fun saveActions(list: List<Action>) {
        prefs.edit().putString(KEY_ACTIONS_JSON, gson.toJson(list)).apply()
        _actions.value = list
    }

    /** 新增或按 id 更新一个动作。 */
    fun upsert(action: Action) {
        val current = _actions.value.toMutableList()
        val index = current.indexOfFirst { it.id == action.id }
        if (index >= 0) {
            current[index] = action
        } else {
            current.add(action)
        }
        saveActions(current)
    }

    /** 按 id 删除一个动作。 */
    fun delete(id: Long) {
        saveActions(_actions.value.filterNot { it.id == id })
    }

    /** 清空全部动作。 */
    fun clear() {
        saveActions(emptyList())
    }

    companion object {
        const val PREF_NAME = "easy_autoclicker_prefs"
        const val KEY_ACTIONS_JSON = "actions_json"
    }
}
