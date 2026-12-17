# EasyAutoClicker 系统架构设计文档（ARCHITECTURE）

> 版本：v1.0 · 日期：2026-12-17 · 作者：高见远（Gao，架构师）
> 输入：许清楚（Xu）的 PRD（v1.0 MVP）+ 主理人已确认默认值与技术事实
> 状态：已定稿，可供工程师实现

---

## 0. 设计前提与已确认默认值（直接采用，不再询问）

| 项目 | 取值 |
|---|---|
| 应用名 / 包名 | EasyAutoClicker / `com.github.grassyi.easyautoclicker` |
| 界面语言 | 中文（简体） |
| 许可证 | MIT |
| 仓库 | `https://github.com/Grassyi/EasyAutoClicker`（空仓库，用户稍后创建） |
| minSdk / targetSdk / compileSdk | 26 / 35 / 35 |
| 默认点击时长 / 滑动时长 | 100 ms / 300 ms（均可在 UI 调整） |
| 随机时长分布 | 区间内均匀分布（含下界、不含上界） |
| 随机落点（圆形） | `r = R * sqrt(random())`，`θ = 2π * random()`，面积均匀 |
| 随机落点（矩形） | x、y 各自在区间内独立均匀 |
| 屏幕关闭时 | 不执行（停止任务，不自动恢复） |
| 无障碍服务断开时 | 自动停止任务 |
| 手势半径退化为 0 时 | 退化为精确点击 |
| 本机环境 | 无 Android SDK / Gradle / gh CLI，仅 Java 21；本地只写文本源码 |
| APK 构建 | 仅由 GitHub Actions 云端构建；不依赖 `gradle-wrapper.jar` 二进制文件 |
| 资源约束 | 只使用 XML vector drawable / adaptive icon，不引入二进制 PNG |

---

## Part A：系统设计

### 1. 实现方案与框架选型

#### 1.1 核心技术挑战

1. **免 root 派发手势**：必须在 `AccessibilityService` 中通过 `dispatchGesture()` 派发，且服务配置 XML 需声明 `android:canPerformGestures="true"`。Path 坐标是像素 px，零长度路径会被拒绝，因此点击要用极短位移（`lineTo(x + 0.01f, y)`）。派发是异步的，返回 boolean 仅代表"提交成功"，不代表"执行完成"。
2. **屏幕取点且不引入悬浮窗权限**：需要用 `TYPE_ACCESSIBILITY_OVERLAY` 从无障碍服务自身的 `WindowManager` 添加全屏透明 View。该类型是系统为无障碍服务保留的窗口类型，**不需要 `SYSTEM_ALERT_WINDOW` 权限**——这是本方案的关键确认点（详见 1.3）。
3. **可中断的节奏控制**：每个动作开始前按"固定值"或"随机区间"计算延时，然后**可中断地等待**；`stop()` 必须能立即取消等待并阻止后续任何派发。
4. **生命周期安全**：服务被系统关闭、屏幕熄灭、Activity 被销毁时都不能残留"幽灵点击"，需要统一的单一控制器持有任务 Job 并在各生命周期回调中收口。
5. **无本地构建环境**：Gradle 配置必须自洽，CI 用 `gradle/actions/setup-gradle@v4` 指定 Gradle 版本并直接调用 `gradle assembleDebug`，不能依赖 wrapper jar。
6. **随机可视化一致性**：预览的半透明圆圈半径必须与实际落点最大偏移严格一致，圆形用 `R*sqrt(u)` 保证面积均匀而非半径均匀。

#### 1.2 技术栈选型

| 层 | 选型 | 理由 |
|---|---|---|
| 语言 | Kotlin（2.0.x） | 现代 Android 官方首选；与协程、Compose 生态一致 |
| UI | **Jetpack Compose + Material 3** | 声明式 UI 适合动作列表 / 编辑表单 / 滑块预览；状态驱动，代码量小 |
| 架构模式 | **MVVM + Repository**（单向数据流） | UI 只观察 `StateFlow`，业务收敛到 ViewModel 与 Controller，易测 |
| DI | **手动 AppContainer（Application 级服务定位器）** | 避免 Hilt/KSP 带来的额外构建复杂度与 CI 风险；MVP 依赖很少，手动装配足够清晰 |
| 异步 | Kotlin Coroutines + `StateFlow` | `delay` 天然可取消，完美匹配"每步等待可中断"的需求 |
| 持久化 | SharedPreferences + **Gson**（JSON 数组字符串） | 零代码生成、依赖单一、CI 构建稳定；满足 PRD 明确要求 |
| 导航 | `navigation-compose` | 单 Activity 三页面（引导 / 列表 / 编辑），标准稳定 |
| 手势 | `AccessibilityService.dispatchGesture` + `Path` + `StrokeDescription` | PRD 指定的唯一免 root 方案 |
| 取点层 | `WindowManager` + `TYPE_ACCESSIBILITY_OVERLAY` + 自定义 View(`onDraw`) | 免悬浮窗权限；Canvas 画半透明圆/矩形所见即所得 |
| 通知 | `AccessibilityService.startForeground(id, notification)` + 通知渠道 | API 26+ 无障碍服务可置前台；常驻提示 + 快捷停止 |
| 构建 | AGP 8.6.x + Gradle 8.9（CI 提供）+ JDK 21（Temurin） | 与 compileSdk 35 / Compose 2.0 兼容组合 |

> **不采用** Hilt、Room、WorkManager、Retrofit 等重型库：MVP 只有一个本地数据源、无网络、无复杂后台调度，引入只会增加无本地构建环境下的失败面。

#### 1.3 关键确认：取点层与范围预览的实现方式（TYPE_ACCESSIBILITY_OVERLAY）

**结论：采用 `TYPE_ACCESSIBILITY_OVERLAY`，无需 `SYSTEM_ALERT_WINDOW` 权限。**

实现要点（工程师必须严格遵守）：

1. View 必须**从无障碍服务内部**添加到其自身的 `WindowManager`：在 `EasyAutoClickerService` 中调用 `getWindowManager()`（或 `getSystemService(WINDOW_SERVICE)` 后使用服务上下文），不要从 Activity 的 WindowManager 添加，否则会因 token 不匹配抛 `BadTokenException`。
2. `WindowManager.LayoutParams`：
   - `type = TYPE_ACCESSIBILITY_OVERLAY`
   - `width/height = MATCH_PARENT`，`flags = FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`
   - **不要**设置 `FLAG_NOT_TOUCHABLE`（否则收不到触摸）；`format = PixelFormat.TRANSLUCENT`
   - 为覆盖状态栏使坐标与 `dispatchGesture` 对齐，可加 `FLAG_FULLSCREEN`，并在 View 上 `setSystemGestureExclusionRects` 以免边缘返回手势干扰。
3. 触摸捕获：在 View 的 `onTouchEvent` 中读 `event.x / event.y`，由于 View 全屏铺满且从屏幕左上角布局，该值即为屏幕像素坐标，与 `dispatchGesture` 坐标系一致（**待实机验证项见 §5**）。
4. 范围预览：在 `onDraw(canvas)` 用带 alpha 的 `Paint` 画圆（`drawCircle(cx, cy, R, paint)`）或矩形（`drawRect(...)`）；半径/宽高由 ViewModel 传入，滑块变化时调用 `invalidate()` 实时重绘。
5. 取消：View `isFocusableInTouchMode = true`，覆写 `dispatchKeyEvent` 捕获 `KEYCODE_BACK` → 关闭 Overlay 并回调"取消"。

#### 1.4 架构分层

```
┌──────────────────────── UI 层 (Compose) ────────────────────────┐
│ MainActivity / AppNavigation / *Screen / *ViewModel / *Card      │
└───────────────┬──────────────────────────────────────────────────┘
                │ StateFlow / 事件
┌───────────────▼────────── 领域层 (Domain) ──────────────────────┐
│ ClickerController（唯一任务入口） / GestureDispatcher            │
│ DelayCalculator / RandomPointGenerator / ActionValidator         │
└───────┬───────────────────────────┬──────────────────────────────┘
        │                           │
┌───────▼──────────┐   ┌────────────▼───────────▲──────────────┐
│ 数据层 Data      │   │ 无障碍层 Accessibility │ 通知          │
│ Action(Model)    │   │ EasyAutoClickerService │ ClickerNotif. │
│ ActionRepository │   │ AccessibilityBridge    │ StopReceiver  │
└──────────────────┘   │ PickPointOverlay       │              │
                       └────────────────────────────────────────┘
```

- **单向依赖**：UI → Domain → Data；Accessibility 与 Notification 作为"设备能力适配器"被 Domain 通过 `AccessibilityBridge` 抽象调用，Service 断开时反向调用 `ClickerController.stop()`（通过单例引用，避免循环依赖）。
- **单一真相源**：`ClickerController` 是唯一持有"任务是否运行 / 当前索引"的地方；任何入口（App 按钮、通知停止、服务断开、息屏）都只调用 `start()/stop()`。

---

### 2. 文件列表（相对路径 + 职责）

> 根路径：`auto-clicker/`。所有 Kotlin 文件位于 `app/src/main/java/com/github/grassyi/easyautoclicker/` 下（下表用包名简写前缀 `…/` 代替）。

#### 2.1 构建配置与工程文件

| 文件 | 职责 |
|---|---|
| `settings.gradle.kts` | 声明 `rootProject.name = "EasyAutoClicker"`，包含 `:app` |
| `build.gradle.kts` | 根构建文件，声明 AGP / Kotlin / Compose 插件版本（apply false） |
| `gradle.properties` | `android.useAndroidX=true`、`kotlin.code.style=official`、JVM 参数 |
| `app/build.gradle.kts` | 应用插件；`namespace`/`compileSdk 35`/`minSdk 26`/`targetSdk 35`；`versionCode 1`/`versionName "0.1.0"`；Compose / Gson / 协程 / lifecycle / navigation 依赖；签名使用 debug 默认签名 |
| `app/proguard-rules.pro` | 保留 Gson 模型字段规则（debug 构建不混淆，规则为将来 release 准备） |
| `.gitignore` | 忽略 `.gradle/`、`build/`、`.idea/`、`local.properties`、`*.apk` |
| `README.md` | 功能、使用、权限与隐私说明、构建步骤、免责声明、许可证 |
| `LICENSE` | MIT License 全文（Copyright 2026 Grassyi） |

#### 2.2 CI / CD

| 文件 | 职责 |
|---|---|
| `.github/workflows/build.yml` | push 到 main 与 tag 触发：checkout → Temurin JDK 21 → `android-actions/setup-android@v3` + `sdkmanager "platforms;android-35" "build-tools;35.0.0"` → `gradle/actions/setup-gradle@v4`（`gradle-version: 8.9`）→ `gradle assembleDebug` → 重命名 APK 为 `EasyAutoClicker-v0.1.0-debug.apk` → 上传 artifact → tag 时 `softprops/action-gh-release@v2` 发布（权限 `contents: write`）。**明确不使用 gradle-wrapper.jar**。 |

#### 2.3 Manifest 与资源（全部 XML，无二进制）

| 文件 | 职责 |
|---|---|
| `app/src/main/AndroidManifest.xml` | 声明 `EasyAutoClickerApp`、`MainActivity`（launcher）、`EasyAutoClickerService`（`BIND_ACCESSIBILITY_SERVICE` 权限 + intent-filter `android.accessibilityservice.AccessibilityService` + `android:meta-data` 指向 service config）、`StopReceiver`；不使用 `SYSTEM_ALERT_WINDOW` 权限 |
| `app/src/main/res/xml/accessibility_service_config.xml` | **`android:canPerformGestures="true"`**；`android:canRetrieveWindowContent="false"`；`android:notificationTimeout="100"`；`android:accessibilityEventTypes="typeAllMask"`（或 typeWindowStateChanged 最小集） |
| `app/src/main/res/values/strings.xml` | 所有中文文案：应用名、状态、按钮、权限引导、通知标题/内容、校验错误提示 |
| `app/src/main/res/values/colors.xml` | 主题色、范围预览色（半透明蓝）、状态色 |
| `app/src/main/res/values/themes.xml` | Compose M3 桥接主题（`Theme.EasyAutoClicker`），无 ActionBar |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | vector drawable 前景（鼠标指针图形） |
| `app/src/main/res/drawable/ic_launcher_background.xml` | vector drawable 背景 |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | adaptive icon（minSdk 26 只需 anydpi-v26，避免 PNG） |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | adaptive icon 圆形 |
| `app/src/main/res/drawable/ic_notification.xml` | 通知小图标（白色剪影 vector） |
| `app/src/main/res/drawable/ic_action_click.xml` / `ic_action_swipe.xml` / `ic_action_random.xml` / `ic_play.xml` / `ic_stop.xml` / `ic_add.xml` / `ic_delete.xml` / `ic_up.xml` / `ic_down.xml` / `ic_edit.xml` | 列表与按钮所需 vector 图标（Compose `painterResource` 使用） |

#### 2.4 Kotlin 源码

| 文件 | 职责 |
|---|---|
| `…/EasyAutoClickerApp.kt` | `Application`；构建 `AppContainer`（持有 `ActionRepository`、`ClickerController` 等单例），暴露 `Container` 给 Compose/Service 取用 |
| `…/data/model/Action.kt` | 数据类 `Action` + 枚举 `ActionType` / `RangeType` + `RunState`（运行态快照） |
| `…/data/repository/ActionRepository.kt` | `SharedPreferences` + Gson 读写 `actions_json`；`loadActions()/saveActions()/clear()`；内存缓存 + 变更通知 |
| `…/data/validator/ActionValidator.kt` | `validate(Action): ValidationResult`；参数边界与区间合法性校验，产出中文错误文案 |
| `…/domain/DelayCalculator.kt` | `computeDelay(action): Long`：固定值或 `[min,max)` 均匀随机 |
| `…/domain/RandomPointGenerator.kt` | `next(action): PointF`；圆形 `R*sqrt(u)` 面积均匀、矩形 x/y 独立均匀、NONE 精确点；按屏幕宽高 clamp |
| `…/domain/GestureDispatcher.kt` | 封装 `dispatchGesture`：`tap(x,y,durationMs)`、`swipe(sx,sy,ex,ey,durationMs)`；构造 Path/StrokeDescription；点击用 `x+0.01f` |
| `…/domain/ClickerController.kt` | **执行引擎**：`start()/stop()`、协程循环、每步计算延时并 `delay()`、按类型派发、维护 `StateFlow<RunState>`、更新通知、监听息屏/服务断开 |
| `…/accessibility/AccessibilityBridge.kt` | 单例对象，持有当前 Service 弱引用：`attach/detach/getService/isConnected`，供 Dispatcher 与 UI 查询服务状态 |
| `…/accessibility/EasyAutoClickerService.kt` | `AccessibilityService`：`onServiceConnected` 注册 Bridge；`startForeground` 常驻通知；`onInterrupt/onDestroy` → `controller.stop()`；提供 `openPickPointOverlay(action, callback)/closePickPointOverlay()` |
| `…/accessibility/PickPointOverlay.kt` | 自定义 View + WindowManager 添加/移除 `TYPE_ACCESSIBILITY_OVERLAY`；`onTouchEvent` 取坐标；`onDraw` 画半透明圆/矩形；返回键取消 |
| `…/accessibility/StopReceiver.kt` | `BroadcastReceiver`：接收通知"停止"PendingIntent → `controller.stop()` |
| `…/notification/ClickerNotification.kt` | 创建通知渠道（`IMPORTANCE_LOW`）、构建前台通知（标题/当前动作/返回 App / 停止按钮） |
| `…/ui/theme/Theme.kt` | Compose M3 主题、`Color` 定义、Typography |
| `…/ui/MainViewModel.kt` | 动作列表与全局控制：`actions: StateFlow<List<Action>>`、`accessibilityEnabled`、`add/delete/move/update`、`start/stop`，组合 `RunState` |
| `…/ui/ActionEditorViewModel.kt` | 编辑态 `draft: MutableStateFlow<Action>`、`validation: StateFlow<ValidationResult>`；`setType/setRange/setDelay/.../save()` |
| `…/ui/AppNavigation.kt` | Compose NavHost：PermissionGuide / ActionList / ActionEditor 路由与参数传递 |
| `…/ui/screen/PermissionGuideScreen.kt` | 权限说明、隐私承诺、「去开启」按钮（跳 `Settings.ACTION_ACCESSIBILITY_SETTINGS`） |
| `…/ui/screen/ActionListScreen.kt` | 状态条、动作卡片列表（上移/下移/编辑/删除）、「+ 添加动作」、「开始/停止」 |
| `…/ui/screen/ActionEditorScreen.kt` | 类型选择、取点按钮、X/Y 只读、范围类型与滑块、半透明范围预览（Compose Canvas）、延时/随机区间/时长输入、保存/取消、错误提示 |
| `…/ui/component/ActionCard.kt` | 单个动作卡片 Composable（序号、类型图标、参数摘要、操作按钮） |
| `…/ui/component/RangePreview.kt` | 配置页内用 Compose `Canvas` 绘制的半透明圆/矩形预览（与 Overlay 使用同一套半径语义） |

---

### 3. 数据结构与接口（UML 类图）

```mermaid
classDiagram
    class Action {
        +Long id
        +ActionType type
        +Float centerX
        +Float centerY
        +RangeType rangeType
        +Float radius
        +Float width
        +Float height
        +Long delayMs
        +Boolean useRandomDelay
        +Long delayMinMs
        +Long delayMaxMs
        +Long clickDurationMs
        +Float swipeStartX
        +Float swipeStartY
        +Float swipeEndX
        +Float swipeEndY
        +Long swipeDurationMs
        +copy() Action
    }
    class ActionType {
        <<enumeration>>
        SINGLE_CLICK
        RANDOM_CLICK
        SWIPE
    }
    class RangeType {
        <<enumeration>>
        NONE
        CIRCLE
        RECT
    }
    class RunState {
        +Boolean running
        +Int currentIndex
        +Action? currentAction
        +String? message
    }
    class ValidationResult {
        +Boolean valid
        +String? errorMessage
    }
    class ActionRepository {
        -SharedPreferences prefs
        -Gson gson
        -MutableStateFlowOfActions _actions
        +StateFlowOfActions actions
        +loadActions() List~Action~
        +saveActions(List~Action~) Unit
        +upsert(Action) Unit
        +delete(Long) Unit
        +clear() Unit
    }
    class ActionValidator {
        +validate(Action) ValidationResult
    }
    class DelayCalculator {
        +computeDelay(Action) Long
    }
    class RandomPointGenerator {
        +next(Action) PointF
        +circlePoint(Float cx, Float cy, Float r) PointF
        +rectPoint(Float cx, Float cy, Float w, Float h) PointF
        +exactPoint(Float cx, Float cy) PointF
    }
    class GestureDispatcher {
        -AccessibilityBridge bridge
        +tap(Float x, Float y, Long durationMs) Boolean
        +swipe(Float sx, Float sy, Float ex, Float ey, Long durationMs) Boolean
        -dispatchGestures(Path, Long) Boolean
    }
    class ClickerController {
        -ActionRepository repository
        -GestureDispatcher dispatcher
        -DelayCalculator delayCalculator
        -RandomPointGenerator pointGenerator
        -ClickerNotification notifier
        -Job? runningJob
        -MutableStateFlow~RunState~ _state
        +StateFlow~RunState~ state
        +start() Unit
        +stop() Unit
        +isRunning() Boolean
        +onScreenOff() Unit
        +onServiceDisconnected() Unit
        -runLoop() Unit
    }
    class AccessibilityBridge {
        -EasyAutoClickerService? service
        +attach(EasyAutoClickerService) Unit
        +detach(EasyAutoClickerService) Unit
        +getService() EasyAutoClickerService?
        +isConnected() Boolean
    }
    class EasyAutoClickerService {
        -PickPointOverlay? overlay
        +onServiceConnected() Unit
        +onInterrupt() Unit
        +onDestroy() Unit
        +startForegroundNotification(RunState) Unit
        +stopForegroundNotification() Unit
        +openPickPointOverlay(Action, Function1~PointF~) Unit
        +closePickPointOverlay() Unit
        +dispatch(Path, Long) Boolean
    }
    class PickPointOverlay {
        -WindowManager windowManager
        -View rootView
        -Action draft
        -Function1~PointF~ onPicked
        +show(EasyAutoClickerService, Action, Function1~PointF~) Unit
        +hide() Unit
        +updateRange(Action) Unit
        +onTouchEvent(MotionEvent) Boolean
        +onDraw(Canvas) Unit
        +dispatchKeyEvent(KeyEvent) Boolean
    }
    class ClickerNotification {
        -Context context
        +createChannel() Unit
        +build(RunState) Notification
        +show(id, Notification) Unit
        +cancel(id) Unit
    }
    class StopReceiver {
        +onReceive(Context, Intent) Unit
    }
    class MainViewModel {
        -ActionRepository repository
        -ClickerController controller
        -AccessibilityBridge bridge
        +StateFlowOfActions actions
        +StateFlow~RunState~ runState
        +StateFlow~Boolean~ accessibilityEnabled
        +addAction(ActionType) Unit
        +updateAction(Action) Unit
        +deleteAction(Long) Unit
        +moveAction(Long, Int) Unit
        +start() Boolean
        +stop() Unit
    }
    class ActionEditorViewModel {
        -ActionRepository repository
        -ActionValidator validator
        +MutableStateFlow~Action~ draft
        +StateFlow~ValidationResult~ validation
        +setType(ActionType) Unit
        +setCenter(Float, Float) Unit
        +setRange(RangeType, Float, Float) Unit
        +setDelay(Boolean, Long, Long) Unit
        +setDurations(Long, Long) Unit
        +save() Boolean
    }
    class MainActivity {
        +onCreate(Bundle) Unit
    }
    class AppNavigation {
        +AppNavigation(...) Unit
    }

    Action "1" --> "1" ActionType
    Action "1" --> "1" RangeType
    RunState "1" o-- "0..1" Action
    ActionRepository "1" o-- "0..*" Action
    MainViewModel --> ActionRepository
    MainViewModel --> ClickerController
    MainViewModel --> AccessibilityBridge
    ActionEditorViewModel --> ActionRepository
    ActionEditorViewModel --> ActionValidator
    ActionEditorViewModel ..> Action : 编辑草稿
    ClickerController --> ActionRepository
    ClickerController --> GestureDispatcher
    ClickerController --> DelayCalculator
    ClickerController --> RandomPointGenerator
    ClickerController --> ClickerNotification
    ClickerController "1" --> "0..*" Action : 按序执行
    GestureDispatcher --> AccessibilityBridge
    AccessibilityBridge --> EasyAutoClickerService
    EasyAutoClickerService "1" --> "0..1" PickPointOverlay
    EasyAutoClickerService --> ClickerController : 断开/销毁时 stop()
    EasyAutoClickerService --> ClickerNotification : 前台通知
    PickPointOverlay ..> Action : 取点/预览写回
    StopReceiver --> ClickerController
    MainActivity --> AppNavigation
    AppNavigation --> MainViewModel
    AppNavigation --> ActionEditorViewModel
```

**关键接口契约（工程师需严格遵守）：**

| 接口 | 契约 |
|---|---|
| `GestureDispatcher.tap(x, y, durationMs)` | 构造 `Path.moveTo(x, y); path.lineTo(x + 0.01f, y)`，`StrokeDescription(path, 0, durationMs)`；返回 true 仅表示提交成功 |
| `GestureDispatcher.swipe(sx, sy, ex, ey, durationMs)` | `Path.moveTo(sx, sy); path.lineTo(ex, ey)`，`durationMs` 由配置传入（默认 300） |
| `DelayCalculator.computeDelay` | `useRandomDelay=false` → `delayMs`；否则 `Random.nextLong(min, max+1)`（含边界），非法区间回退到 `delayMs` 前先被 Validator 拦截 |
| `RandomPointGenerator.next` | NONE→精确点；CIRCLE→`r=radius*sqrt(u1)`, `θ=2π*u2`；RECT→`cx+(u-0.5)*w`, `cy+(v-0.5)*h`；最后 clamp 到 `[0, screenW/H]` |
| `ClickerController.runLoop` | 每轮：`computeDelay` → `delay(ms)`（job 取消即抛 `CancellationException` 退出）→ 检查 `isActive` 与 `bridge.isConnected()` → 派发手势 → 更新 `RunState` 与通知 → `index=(index+1)%size` |
| `ClickerController.start()` | 前置校验：actions 非空、每条 `ValidationResult.valid`、service 已连接；否则 `RunState.message` 给出中文原因并返回 false |
| `stop()` | 取消 `runningJob`、清理通知、置 `running=false`；**保证调用后 1 秒内不再派发任何手势** |

---

### 4. 程序调用流程（时序图）

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant M as MainActivity/AppNavigation
    participant VM as MainViewModel
    participant C as ClickerController
    participant R as ActionRepository
    participant B as AccessibilityBridge
    participant S as EasyAutoClickerService
    participant D as GestureDispatcher
    participant O as PickPointOverlay
    participant N as ClickerNotification
    participant SR as StopReceiver

    %% ===== 阶段1：启动与授权 =====
    U->>M: 打开 App
    M->>VM: init / 观察 accessibilityEnabled
    VM->>B: isConnected()
    B-->>VM: false
    VM-->>M: 展示 PermissionGuideScreen
    U->>M: 点击「去开启」
    M->>S: startActivity(ACTION_ACCESSIBILITY_SETTINGS)
    U->>S: 在系统设置开启服务
    S->>B: onServiceConnected() attach(this)
    S->>N: createChannel() + startForeground(通知)
    B-->>VM: isConnected() = true (onResume 重新查询)
    M->>VM: 切换到 ActionListScreen

    %% ===== 阶段2：新建动作 + 取点 =====
    U->>M: 点击「+ 添加动作」
    M->>VM: addAction(SINGLE_CLICK)
    VM->>R: upsert(新 Action)
    R-->>VM: actions StateFlow 更新
    U->>M: 进入编辑页, 点击「在屏幕上取点」
    M->>S: openPickPointOverlay(draft, callback)
    S->>O: show(service, draft, onPicked)
    O->>O: onDraw 画半透明圆/矩形预览
    U->>O: 触摸屏幕 (x,y)
    O->>O: onTouchEvent 捕获坐标 / invalidate 实时重绘
    U->>O: 点击确定 / 按返回键
    O->>S: callback(PointF) / 取消
    S->>O: hide()
    O-->>M: 坐标写回 draft
    U->>M: 调整范围滑块 + 保存
    M->>VM: ActionEditorViewModel.save()
    VM->>VM: validator.validate(draft)
    VM->>R: upsert(draft)
    R-->>VM: actions 更新

    %% ===== 阶段3：启动任务与执行循环 =====
    U->>M: 点击「开始」
    M->>VM: start()
    VM->>C: start()
    C->>C: 校验 actions 非空 / 全部 valid / bridge.isConnected()
    C->>N: build(RunState) + startForeground
    loop 每个动作 (i = 0..n-1 循环)
        C->>C: computeDelay(action[i]) → delayMs
        C->>C: delay(delayMs) 可中断等待
        alt 收到 stop() 或 job 取消
            C->>C: 抛出 CancellationException → 退出循环
        end
        C->>B: isConnected()
        alt 单击 / 随机点击
            C->>D: pointGenerator.next(action) → tap(x,y,clickDurationMs)
            D->>S: service.dispatchGesture(Path, StrokeDescription)
            S-->>D: boolean (提交成功)
        else 滑动
            C->>D: swipe(sx,sy,ex,ey,swipeDurationMs)
            D->>S: service.dispatchGesture(Path, StrokeDescription)
        end
        C->>C: state = RunState(running, i, action[i])
        C->>N: show(更新通知: 当前动作序号/类型)
        C->>C: i = (i+1) % n
    end

    %% ===== 阶段4：停止 / 异常收口 =====
    alt 用户点击 App 内「停止」
        U->>M: 点击「停止」
        M->>VM: stop()
        VM->>C: stop()
    else 用户点击通知「停止」
        U->>N: 点击停止 PendingIntent
        N->>SR: onReceive
        SR->>C: stop()
    else 服务被系统关闭 / 息屏
        S->>C: onInterrupt()/onDestroy()/onScreenOff() → stop()
    end
    C->>C: runningJob.cancel() → running=false
    C->>N: stopForeground + cancel(通知)
    C-->>VM: state 更新 → UI 显示「已停止」
```

---

### 5. 待明确事项与假设（Anything UNCLEAR）

> 已按 PRD「待确认问题」与默认值给出**默认方案**；以下为架构层仍需**实机验证或产品确认**的残留项，均不阻塞开发。

| # | 事项 | 架构默认方案 | 风险 / 需确认 |
|---|---|---|---|
| U1 | 取点层坐标与 `dispatchGesture` 坐标系对齐 | 全屏 Overlay + `FLAG_LAYOUT_IN_SCREEN/FLAG_FULLSCREEN`，`event.x/y` 直接作为 px | 部分 OEM ROM 状态栏/导航栏处理不同，需实机校验触点与实际落点误差；若有偏移，用 `WindowMetrics` 校准 |
| U2 | `TYPE_ACCESSIBILITY_OVERLAY` 在定制 ROM 的可用性 | 无需悬浮窗权限；若某 ROM 拒绝添加，降级引导用户授予 `SYSTEM_ALERT_WINDOW`（列为后续可选项，MVP 不实现） | 小米/华为等可能限制；MVP 先以标准 Android 行为为准 |
| U3 | 息屏行为 | 收到 `ACTION_SCREEN_OFF` → `stop()`，息屏后**不自动恢复**，需用户手动重启 | 若产品希望"暂停/恢复"，属行为变更，需 PM 确认 |
| U4 | 通知"停止"实现方式 | 用 `PendingIntent.getBroadcast` → `StopReceiver` → `controller.stop()` | 也可改为 Service action，二者等价；广播更易解耦 |
| U5 | 随机区间边界 | `[min, max]` 含两端（`Random.nextLong(min, max+1)`） | 若 max == Long.MAX_VALUE 需防溢出；UI 已限制上限 |
| U6 | 屏幕尺寸来源 | 从 Service 的 `WindowManager.CurrentWindowMetrics` 获取 px 宽高，供 Generator clamp 与 Overlay 使用 | 多窗口/折叠屏下 Coordinate 空间可能变化；MVP 按默认显示设备处理 |
| U7 | 版本号与产物名 | `versionName 0.1.0` / `versionCode 1`；CI 产物 `EasyAutoClicker-v0.1.0-debug.apk` | 主理人示例名一致；后续发版递增 |
| U8 | `accessibilityEventTypes` 最小集 | 先用 `typeAllMask` 保证兼容，不读取窗口内容（`canRetrieveWindowContent=false`） | P2 条件触发才需要节点信息；MVP 不采集任何用户内容（隐私） |

---

## Part B：任务分解

### 6. 依赖包列表

```kotlin
// 构建插件（根 build.gradle.kts / app/build.gradle.kts）
- com.android.tools.build:gradle (AGP) : 8.6.1          // Android 构建，兼容 Gradle 8.9 / compileSdk 35
- org.jetbrains.kotlin:kotlin-gradle-plugin : 2.0.20    // Kotlin 编译
- org.jetbrains.kotlin.plugin.compose : 2.0.20          // Compose 编译器插件（Kotlin 2.0 起独立）

// 运行依赖（app/build.gradle.kts）
- androidx.core:core-ktx : 1.13.1                       // Kotlin 扩展、Context 相关
- androidx.appcompat:appcompat : 1.7.0                  // 主题桥接（如需）
- androidx.activity:activity-compose : 1.9.3            // Compose 与 Activity 桥接
- androidx.compose:compose-bom : 2024.10.00             // Compose 版本统一
- androidx.compose.ui:ui                                 // Compose UI 基础（版本由 BOM 管理）
- androidx.compose.ui:ui-tooling-preview                 // 预览
- androidx.compose.material3:material3                   // Material 3 组件
- androidx.compose.material:material-icons-extended      // 图标（或仅用 painterResource）
- androidx.lifecycle:lifecycle-viewmodel-compose : 2.8.6 // ViewModel 与 Compose 集成
- androidx.lifecycle:lifecycle-runtime-ktx : 2.8.6       // lifecycleScope / repeatOnLifecycle
- androidx.navigation:navigation-compose : 2.8.3        // 单 Activity 导航
- org.jetbrains.kotlinx:kotlinx-coroutines-android : 1.9.0 // 协程（delay / Job / StateFlow）
- com.google.code.gson:gson : 2.11.0                    // JSON 序列化（SharedPreferences 持久化）

// 工具链（CI 提供，不写入仓库二进制）
- JDK Temurin 21（actions/setup-java@v4）
- Android SDK Platform 35 + Build-Tools 35.0.0（android-actions/setup-android@v3）
- Gradle 8.9（gradle/actions/setup-gradle@v4，通过 gradle-version 指定，无需 wrapper jar）
```

> 说明：不引入 Hilt/KSP、Room、网络库。Gson 的 ProGuard 规则写入 `app/proguard-rules.pro`；debug 构建不开启混淆。

### 7. 任务列表（按依赖排序，共 5 个任务）

#### T01 — 项目基础设施（P0）
- **依赖**：无
- **源文件**：
  `settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`app/build.gradle.kts`、`app/proguard-rules.pro`、`app/src/main/AndroidManifest.xml`、`app/src/main/res/xml/accessibility_service_config.xml`、`app/src/main/res/values/{strings,colors,themes}.xml`、`app/src/main/res/drawable/*.xml`（launcher/notification/action 图标）、`app/src/main/res/mipmap-anydpi-v26/{ic_launcher,ic_launcher_round}.xml`、`…/EasyAutoClickerApp.kt`、`…/ui/theme/Theme.kt`
- **要点**：Gradle/AGP/Kotlin/Compose 版本组合正确；`canPerformGestures=true`；无 `SYSTEM_ALERT_WINDOW` 权限；AppContainer 装配骨架；图标全 XML。

#### T02 — 数据层与领域算法（P0）
- **依赖**：T01
- **源文件**：
  `…/data/model/Action.kt`、`…/data/repository/ActionRepository.kt`、`…/data/validator/ActionValidator.kt`、`…/domain/DelayCalculator.kt`、`…/domain/RandomPointGenerator.kt`
- **要点**：Action 全字段与枚举；Gson+SharedPreferences 持久化 key `actions_json`；校验产出中文错误；圆形面积均匀公式；屏幕边界 clamp。

#### T03 — 执行引擎与无障碍能力（P0）
- **依赖**：T01、T02
- **源文件**：
  `…/domain/GestureDispatcher.kt`、`…/domain/ClickerController.kt`、`…/accessibility/AccessibilityBridge.kt`、`…/accessibility/EasyAutoClickerService.kt`、`…/accessibility/PickPointOverlay.kt`、`…/accessibility/StopReceiver.kt`、`…/notification/ClickerNotification.kt`
- **要点**：`dispatchGesture` 点击极短位移；可中断循环；`startForeground` 通知；`TYPE_ACCESSIBILITY_OVERLAY` 取点与半透明预览；服务断开/息屏/停止三路收口；1 秒内无残留手势。

#### T04 — UI 与交互（P0）
- **依赖**：T01、T02、T03
- **源文件**：
  `…/MainActivity.kt`、`…/ui/AppNavigation.kt`、`…/ui/MainViewModel.kt`、`…/ui/ActionEditorViewModel.kt`、`…/ui/screen/PermissionGuideScreen.kt`、`…/ui/screen/ActionListScreen.kt`、`…/ui/screen/ActionEditorScreen.kt`、`…/ui/component/ActionCard.kt`、`…/ui/component/RangePreview.kt`
- **要点**：三页面导航与权限引导；列表增删改排序；编辑页范围滑块 + Compose Canvas 预览（半径语义与 Overlay 一致）；打开 Overlay 取点回填；校验错误提示；开始/停止按钮状态。

#### T05 — CI 构建与开源工程（P0）
- **依赖**：T01
- **源文件**：
  `.github/workflows/build.yml`、`README.md`、`LICENSE`、`.gitignore`
- **要点**：workflow 用 setup-java(21)+setup-android+setup-gradle(8.9)+`gradle assembleDebug`；产物重命名 `EasyAutoClicker-v0.1.0-debug.apk`；tag 触发 `softprops/action-gh-release@v2`（`contents: write`）；README 含功能/使用/权限/隐私/构建/免责声明。

### 8. 共享知识 / 跨文件约定（Shared Knowledge）

1. **坐标与单位**：一切坐标为 px（`Float`），原点左上；一切时长/延时为 ms（`Long`）；禁止在模型层使用 dp。
2. **持久化契约**：SharedPreferences 文件名 `easy_autoclicker_prefs`，key `actions_json`，值为 `List<Action>` 的 Gson JSON 数组；字段名保持 camelCase，不启用字段重命名。
3. **状态管理**：所有跨层状态用 `StateFlow` 暴露（只读） + `MutableStateFlow`（私有可写）；Compose 用 `collectAsState` 收集；UI 事件一律走 ViewModel 方法，不直接改 Repository。
4. **任务唯一入口**：只有 `ClickerController.start()/stop()` 能改变运行状态；通知、Overlay、Service、UI 全部通过它收口，避免多头控制导致残留执行。
5. **手势派发约束**：`dispatchGesture` 从 Service 主线程调用；Path 必须非零长度（点击用 `x+0.01f`）；boolean 返回值只代表提交成功，不要当作执行完成信号；`durationMs` 用配置值（点击 100 / 滑动 300 默认）。
6. **随机算法**：圆形 `r = radius * sqrt(Random.nextDouble())`、`θ = 2π * Random.nextDouble()`；矩形 x/y 独立均匀；区间随机含两端；生成后 clamp 到 `[0, screenW]`/`[0, screenH]`。
7. **范围语义**：`RangeType.NONE` = 无范围（精确点击）；`CIRCLE` 用 `radius`、`RECT` 用 `width/height`；预览图形（Overlay 与 Compose Canvas）半径/尺寸必须与落点计算**同一来源**，保证所见即所得。
8. **服务与权限检测**：`AccessibilityBridge.isConnected()` 为运行时真相；UI 在 `onResume` 重新查询（用户可能从系统设置返回）；未连接时 `start()` 必须拒绝并给出中文提示。
9. **隐私**：`canRetrieveWindowContent=false`，不读取任何窗口节点/文本/输入内容；README 明确"不联网、不上传、不采集"。
10. **通知渠道**：channel id `easy_autoclicker_running`，`IMPORTANCE_LOW`；通知小图标用 `ic_notification`；返回 App 用 `PendingIntent.getActivity`，停止用 `PendingIntent.getBroadcast("...STOP")` + `StopReceiver`。
11. **错误处理**：校验错误文案统一在 `strings.xml` 定义中文；`RunState.message` 用于向 UI 传递启动失败原因；`delay` 被取消属正常流程，不记错误日志。
12. **版本与产物**：`versionName 0.1.0` / `versionCode 1`；CI 产物名 `EasyAutoClicker-v0.1.0-debug.apk`；debug 用默认签名，可直接安装。
13. **资源约束**：仅 XML vector / adaptive icon，禁止二进制图片；Compose 图标优先 `painterResource` 引用 drawable。

### 9. 任务依赖图

```mermaid
graph TD
    T01[T01 项目基础设施<br/>Gradle/Manifest/资源/AppContainer]
    T02[T02 数据层与领域算法<br/>Action/Repository/校验/随机/延时]
    T03[T03 执行引擎与无障碍<br/>Controller/Dispatcher/Service/Overlay/通知]
    T04[T04 UI 与交互<br/>导航/ViewModel/三页面/组件]
    T05[T05 CI 与开源工程<br/>workflow/README/LICENSE]

    T01 --> T02
    T01 --> T03
    T01 --> T04
    T01 --> T05
    T02 --> T03
    T02 --> T04
    T03 --> T04
```

> 依赖说明：T02/T03/T04/T05 均只直接依赖 T01 或相邻层，避免过长线性链；T03 与 T04 可在 T02 完成后并行推进（T04 的 Controller 接口以 §3 契约为依据先行编码）。

---

## 附录：验收追溯矩阵（需求 → 实现落点）

| 需求 | 主要落点 |
|---|---|
| P0-1 无障碍接入 | `EasyAutoClickerService`、`accessibility_service_config.xml`、`PermissionGuideScreen`、`AccessibilityBridge` |
| P0-2 取点与可视化 | `PickPointOverlay`（TYPE_ACCESSIBILITY_OVERLAY）、`RangePreview` |
| P0-3 数据模型与持久化 | `Action.kt`、`ActionRepository.kt` |
| P0-4 序列编辑器 | `ActionListScreen`、`ActionEditorScreen`、两个 ViewModel |
| P0-5 定点定时连点 | `ClickerController.runLoop`、`DelayCalculator` |
| P0-6 每动作参数 | `Action` 全字段、`ActionValidator`、`DelayCalculator`、`RandomPointGenerator` |
| P0-7 多点/序列执行 | `ClickerController.runLoop`（`i=(i+1)%n`） |
| P0-8 滑动手势 | `GestureDispatcher.swipe` |
| P0-9 随机区域点击 | `RandomPointGenerator` |
| P0-10 启动/停止控制 | `ClickerController`、`ClickerNotification`、`StopReceiver` |
| P0-11 参数校验 | `ActionValidator`、`ActionEditorViewModel` |
| P0-12 开源与 APK 构建 | `.github/workflows/build.yml`、`README.md`、`LICENSE` |

> **需求编号说明（避免上下游对齐歧义）**：本文附录、任务列表使用 team-lead 任务说明下发的**归并版 PRD 编号**（P0-1 ~ P0-12 全部属于 MVP）。产品经理 `docs/PRD.md` 文件使用另一套编号，其 MVP = P0-01~06 + P1-01~07。两者**功能范围一致**，对应关系如下：
>
> | PM 文件编号 | 本文编号 |
> |---|---|
> | P0-01 无障碍接入与授权引导 | P0-1 |
> | P0-02 基础设置 / 主界面 | P0-4 |
> | P0-03 定点定时连点 | P0-5 |
> | P0-04 多点 / 序列点击 | P0-7 |
> | P0-05 每动作点独立参数框架 | P0-6 |
> | P0-06 全局启停 | P0-10 |
> | P1-01 滑动手势 | P0-8 |
> | P1-02 随机区域点击 | P0-9 |
> | P1-03 随机时长范围 | P0-6 |
> | P1-04 点击范围随机分布 | P0-6 / P0-9 |
> | P1-05 范围半透明圆圈可视化 | P0-2 / P0-6 |
> | P1-06 配置持久化 | P0-3 |
> | P1-07 开源仓库配套 | P0-12 |
>
> 两版中被列为 P1/P2 的项（悬浮窗、运行上限、配置导入导出、放大镜、条件触发、坐标相对化、手势录制、多语言等）**均不在 MVP 范围**，未纳入 T01~T05 任务列表。

**验收标准（AC）对照与验证落点**（供 QA 一致性审查直接逐条核对）：

| AC | 判定要点 | 架构落点 / 验证方式 |
|---|---|---|
| AC-01 免 root 安装 | API 26+ 未 root 设备可安装运行；targetSdk 面向 Android 14/15 | Manifest 不申请 `SYSTEM_ALERT_WINDOW`；T01 + T05 云端产出 debug APK |
| AC-02* 无障碍授权 | 未开启时引导跳转；返回后显示"已就绪"，可执行一次有效点击 | `PermissionGuideScreen` + `AccessibilityBridge.isConnected()`（onResume 重查）+ `GestureDispatcher.tap` |
| AC-03 定点连点 | 间隔误差 ≤ ±10% | `DelayCalculator` + `ClickerController.runLoop`；真机计时测量 |
| AC-04 停止响应 | 停止后 1 秒内无新点击/滑动 | `ClickerController.stop()` 取消 Job + 每步 `isActive`/`isConnected()` 双检查 |
| AC-05 序列顺序 | 严格 1→2→3 并循环 | `runLoop` 的 `i = (i+1) % n` |
| AC-06 参数独立 | 修改任一动作点不影响其他点 | `Action` 不可变数据类 + `Repository.upsert` 按 id 定位 |
| AC-07 随机时长 | 实测延时均落在 `[min, max]` 内 | `DelayCalculator` `nextLong(min, max+1)` + `ActionValidator` 前置拦截非法区间 |
| AC-08 范围随机与可视化 | 落点均在圆圈内；圆圈半径与落点最大偏移一致 | `RandomPointGenerator` 面积均匀公式 + `PickPointOverlay.onDraw` / `RangePreview` 共用同一半径语义 |
| AC-09 配置持久化 | 重启后动作序列与参数完整恢复 | `ActionRepository` Gson + SharedPreferences（`actions_json`） |
| AC-10 自动构建 | Actions 触发后产出可安装 APK | `.github/workflows/build.yml`（`gradle assembleDebug` + 产物重命名） |

> \* PM 的 `docs/PRD.md` 验收表第二行原编号误写为 `P0-01`，PM 已确认笔误并于 2026-12-17 修正为 `AC-02`（现表内编号为连续的 AC-01~AC-10）；本文 AC-02 映射与之相符。
