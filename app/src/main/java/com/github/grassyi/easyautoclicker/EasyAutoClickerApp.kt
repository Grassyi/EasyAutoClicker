package com.github.grassyi.easyautoclicker

import android.app.Application
import android.content.Context
import com.github.grassyi.easyautoclicker.accessibility.AccessibilityBridge
import com.github.grassyi.easyautoclicker.data.repository.ActionRepository
import com.github.grassyi.easyautoclicker.data.validator.ActionValidator
import com.github.grassyi.easyautoclicker.domain.ClickerController
import com.github.grassyi.easyautoclicker.domain.DelayCalculator
import com.github.grassyi.easyautoclicker.domain.GestureDispatcher
import com.github.grassyi.easyautoclicker.domain.RandomPointGenerator
import com.github.grassyi.easyautoclicker.notification.ClickerNotification

/**
 * 应用入口。在 Application 级别构造所有单例依赖，避免引入 Hilt/KSP。
 */
class EasyAutoClickerApp : Application() {

    /** 全局服务定位器，供 Activity / Service / Compose 取用。 */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}

/**
 * 手动依赖装配容器。
 *
 * 依赖关系为单向：UI -> Controller -> (Repository / Dispatcher / Calculator / Generator / Notifier)。
 * AccessibilityBridge 为单例 object，Service 在连接时向其注册自身，从而避免循环构造。
 */
class AppContainer(appContext: Context) {

    val bridge: AccessibilityBridge = AccessibilityBridge

    val repository: ActionRepository = ActionRepository(appContext)

    val validator: ActionValidator = ActionValidator(appContext)

    val notifier: ClickerNotification = ClickerNotification(appContext)

    val delayCalculator: DelayCalculator = DelayCalculator()

    val pointGenerator: RandomPointGenerator = RandomPointGenerator()

    val dispatcher: GestureDispatcher = GestureDispatcher()

    val controller: ClickerController = ClickerController(
        context = appContext,
        repository = repository,
        dispatcher = dispatcher,
        delayCalculator = delayCalculator,
        pointGenerator = pointGenerator,
        validator = validator,
        notifier = notifier
    )
}
