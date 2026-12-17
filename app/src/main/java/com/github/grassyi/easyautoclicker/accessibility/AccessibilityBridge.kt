package com.github.grassyi.easyautoclicker.accessibility

import java.lang.ref.WeakReference

/**
 * 无障碍服务桥接单例。
 *
 * 持有当前 Service 的弱引用，供 GestureDispatcher 派发手势、UI 查询连接状态。
 * Service 在 onServiceConnected/onDestroy 中注册与注销。
 */
object AccessibilityBridge {

    @Volatile
    private var serviceRef: WeakReference<EasyAutoClickerService>? = null

    /** 注册服务。 */
    fun attach(service: EasyAutoClickerService) {
        serviceRef = WeakReference(service)
    }

    /** 注销服务，仅当传入的实例与当前持有的一致时才清除。 */
    fun detach(service: EasyAutoClickerService) {
        if (serviceRef?.get() === service) {
            serviceRef = null
        }
    }

    /** 取得当前服务实例，可能为空。 */
    fun getService(): EasyAutoClickerService? = serviceRef?.get()

    /** 服务是否处于连接状态——这是运行时权限/连接状态的唯一真相源。 */
    fun isConnected(): Boolean = getService() != null
}
