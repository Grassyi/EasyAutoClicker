package com.github.grassyi.easyautoclicker.domain

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.accessibility.AccessibilityBridge
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.ActionType
import com.github.grassyi.easyautoclicker.data.model.RunState
import com.github.grassyi.easyautoclicker.data.repository.ActionRepository
import com.github.grassyi.easyautoclicker.data.validator.ActionValidator
import com.github.grassyi.easyautoclicker.notification.ClickerNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 执行引擎：整个应用唯一可以改变运行状态的地方。
 *
 * 所有入口（App 按钮、通知停止、服务断开、息屏）都只调用 start()/stop()，
 * 配合可取消的 delay 保证 stop() 之后 1 秒内不再派发任何手势。
 */
class ClickerController(
    private val context: Context,
    private val repository: ActionRepository,
    private val dispatcher: GestureDispatcher,
    private val delayCalculator: DelayCalculator,
    private val pointGenerator: RandomPointGenerator,
    private val validator: ActionValidator,
    private val notifier: ClickerNotification
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var runningJob: Job? = null

    /** 最近一次 stop() 的时刻，用于保证停止后 1 秒内不再派发手势。 */
    @Volatile
    private var stoppedAtMs: Long = 0L

    private val _state = MutableStateFlow(RunState())
    val state: StateFlow<RunState> = _state.asStateFlow()

    /** 息屏广播接收器：息屏即停止，不自动恢复。 */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            onScreenOff()
        }
    }

    init {
        context.registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    /** 当前是否正在运行。 */
    fun isRunning(): Boolean = runningJob?.isActive == true

    /**
     * 启动任务。前置校验失败时把中文原因写入 RunState.message 并返回 false。
     */
    fun start(): Boolean {
        if (isRunning()) return true

        val actions = repository.actions.value
        if (actions.isEmpty()) {
            _state.value = RunState(message = context.getString(R.string.error_no_actions))
            return false
        }
        if (!AccessibilityBridge.isConnected()) {
            _state.value = RunState(message = context.getString(R.string.error_service_not_connected))
            return false
        }
        val invalid = actions.firstOrNull { !validator.validate(it).valid }
        if (invalid != null) {
            _state.value = RunState(message = context.getString(R.string.error_invalid_action))
            return false
        }

        // 从 Service 的 WindowManager 读取当前屏幕像素尺寸，供落点 clamp 使用。
        AccessibilityBridge.getService()?.let { service ->
            val (width, height) = service.getScreenSize()
            pointGenerator.setScreenSize(width, height)
        }

        // LAZY + 显式 start()：保证 runningJob 在执行前已赋值，避免 stop() 竞态。
        val job = scope.launch(start = CoroutineStart.LAZY) {
            runLoop(actions)
        }
        runningJob = job
        job.start()

        _state.value = RunState(running = true, currentIndex = 0)
        showNotification(_state.value)
        return true
    }

    /**
     * 停止任务。取消协程使 delay 立即抛出 CancellationException，
     * 循环内在派发前再次检查 isActive，从而保证不会再产生残留手势。
     */
    fun stop() {
        stoppedAtMs = SystemClock.elapsedRealtime()
        runningJob?.cancel()
        runningJob = null
        notifier.cancel(ClickerNotification.NOTIFICATION_ID)
        _state.value = RunState(running = false)
    }

    /** 屏幕熄灭时调用。 */
    fun onScreenOff() {
        stop()
    }

    /** 无障碍服务断开时调用。 */
    fun onServiceDisconnected() {
        stop()
    }

    /** 实际执行循环，按顺序循环遍历动作快照。 */
    private suspend fun runLoop(actions: List<Action>) {
        val job = currentCoroutineContext()[Job]
        var index = 0
        try {
            while (job?.isActive == true && actions.isNotEmpty()) {
                val action = actions[index]

                val waitMs = delayCalculator.computeDelay(action)
                delay(waitMs)
                if (job?.isActive != true) break

                if (!AccessibilityBridge.isConnected()) {
                    stop()
                    break
                }

                // dispatchGesture 必须在主线程提交；派发前二次检查 isActive。
                withContext(Dispatchers.Main) {
                    val withinStopCooldown =
                        stoppedAtMs != 0L && SystemClock.elapsedRealtime() - stoppedAtMs < 1000L
                    if (job?.isActive == true && !withinStopCooldown) {
                        when (action.type) {
                            ActionType.SINGLE_CLICK, ActionType.RANDOM_CLICK -> {
                                val point = pointGenerator.next(action)
                                dispatcher.tap(point.x, point.y, action.clickDurationMs)
                            }
                            ActionType.SWIPE -> {
                                dispatcher.swipe(
                                    action.swipeStartX,
                                    action.swipeStartY,
                                    action.swipeEndX,
                                    action.swipeEndY,
                                    action.swipeDurationMs
                                )
                            }
                        }
                    }
                }
                if (job?.isActive != true) break

                val nextState = RunState(
                    running = true,
                    currentIndex = index,
                    currentAction = action
                )
                _state.value = nextState
                showNotification(nextState)

                index = (index + 1) % actions.size
            }
        } catch (e: CancellationException) {
            // 正常停止路径，不记录错误。
        } finally {
            if (job?.isActive != true) {
                notifier.cancel(ClickerNotification.NOTIFICATION_ID)
                if (_state.value.running) {
                    _state.value = RunState(running = false)
                }
            }
        }
    }

    /** 发送/更新常驻通知（使用 NotificationManagerCompat.notify，不启用前台服务）。 */
    private fun showNotification(state: RunState) {
        notifier.show(ClickerNotification.NOTIFICATION_ID, notifier.build(state))
    }
}
