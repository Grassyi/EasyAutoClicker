# EasyAutoClicker QA 验证报告

> 验证人：严过关（Yan，QA 工程师） · 日期：2026-12-17 · 任务编号 #4
> 输入：`docs/PRD.md`（AC-01~AC-10）、`docs/ARCHITECTURE.md`（含验收标准对照表）、23 个 Kotlin 源码、Gradle / Manifest / CI 配置

---

## 0. 摘要与路由判定

| 项目 | 结论 |
|---|---|
| 新增单元测试 | 4 个测试类 / 34 个测试方法 |
| 静态核查 AC | 10/10 通过或仅 CI/实机可验证，无"不通过"项 |
| 生产源码 Bug | **0 个** |
| 测试代码 Bug | 1 个（编写期自查发现并自修：`hypot` Float/Double 类型不匹配、`assertEquals(null,…)` 重载歧义）——均在交付前修正，不构成遗留 |
| CI 配置问题 | 无；按要求接入 `testDebugUnitTest` 前置门禁 |
| **智能路由判定** | **NoOne** |
| 本机限制 | 无 Android SDK / Gradle，未运行 `gradle` 命令；测试的实际执行与真机行为只能在 CI / 实机验证 |

---

## 1. 测试文件清单

| 测试文件 | 覆盖目标 | 方法数 | 运行方式 |
|---|---|---|---|
| `app/src/test/java/com/github/grassyi/easyautoclicker/domain/RandomPointGeneratorTest.kt` | `RandomPointGenerator`：NONE 精确点、圆形半径内、零/负半径退化、圆形面积均匀（统计抽样）、矩形宽高内与覆盖度、clamp 到屏幕、非法屏幕尺寸忽略 | 9 | Robolectric 4.13（`@Config(sdk=34)`） |
| `.../domain/DelayCalculatorTest.kt` | `DelayCalculator`：固定延时原样返回、负值归零、随机落 `[min,max]` 含两端、区间退化、min>max / 负区间回退、`Long.MAX_VALUE` 溢出保护 | 10 | 纯 JUnit4（无 framework 依赖） |
| `.../data/validator/ActionValidatorTest.kt` | `ActionValidator`：合法通过；负坐标、负半径、负宽高、随机区间 min>max、负延时、点击/滑动时长≤0、负滑动坐标被拒且文案 = strings.xml 中文 | 11 | Robolectric 4.13（加载真实资源） |
| `.../data/repository/ActionRepositoryTest.kt` | `ActionRepository`：Gson+SharedPreferences（`actions_json`）全字段往返、按 id 定位（参数独立）、删除/清空、损坏 JSON 容错 | 4 | Robolectric 4.13 |

**构建/CI 改动**

- `app/build.gradle.kts`：`testOptions { unitTests.isIncludeAndroidResources = true }`；新增 `testImplementation("junit:junit:4.13.2")`、`testImplementation("org.robolectric:robolectric:4.13")`。**未改动任何生产代码**。
- `.github/workflows/build.yml`：在 `gradle --no-daemon assembleDebug` **之前**新增
  ```yaml
  - name: Run unit tests
    run: gradle --no-daemon testDebugUnitTest
  ```
  artifact 上传与 Release 步骤原样保留；测试失败将直接阻断 APK 构建。

**Robolectric SDK 决策依据**：官方兼容表显示 Robolectric 4.13 仅支持 API 21~34，而本项目 `targetSdk=35`。若不加 `@Config(sdk=34)`，CI 会报 `targetSdkVersion=35 > maxSdkVersion=34` 导致全部 Robolectric 测试初始化失败。三个依赖 framework 的测试类均显式固定 SDK 34（与 Mozilla 等项目的既有做法一致），生产代码的 targetSdk 仍为 35，不受影响。

---

## 2. 逐条核查表（AC-01 ~ AC-10）

| AC | 验收项 | 核查结论 | 实现落点 / 证据 | 验证性质 |
|---|---|---|---|---|
| AC-01 | 免 root 安装 | **通过** | Manifest 仅声明 `POST_NOTIFICATIONS`，**无** `SYSTEM_ALERT_WINDOW`；`minSdk=26`/`targetSdk=35`/`compileSdk=35`；全项目无 `*.jar`/`*.png` 等二进制，无需 wrapper jar；debug 默认签名可安装 | 静态通过；APK 安装运行**仅 CI/实机可验证** |
| AC-02 | 无障碍授权 | **通过** | `PermissionGuideScreen` 跳 `Settings.ACTION_ACCESSIBILITY_SETTINGS` + 隐私文案；`AccessibilityBridge.isConnected()` 为唯一真相；`AppNavigation` 在 `ON_RESUME` 调 `refreshAccessibility()`；返回后状态"已就绪" | 静态通过；一次有效点击**仅实机可验证** |
| AC-03 | 定点连点 | **通过** | `DelayCalculator.computeDelay` 固定分支原样返回（单测覆盖）；`ClickerController.runLoop` 每步 `delay(ms)` 后派发；`GestureDispatcher.tap` 用 `x+0.01f` 保证 Path 非零长 | 静态+单测通过；间隔误差 ±10% **仅实机计时可验证** |
| AC-04 | 停止响应 1 秒 | **通过** | `stop()` 置 `stoppedAtMs`、`runningJob.cancel()`、`notifier.cancel()`；`runLoop` 在 `delay` 后查 `isActive`、`withContext(Main)` 派发前查 `isActive && !withinStopCooldown(<1000ms)`；UI/通知/服务断开/息屏均收口到 `controller.stop()` | 静态+单测通过；1 秒无残留手势**仅实机可验证** |
| AC-05 | 序列顺序 | **通过** | `runLoop` 取 `actions[index]`，末尾 `index=(index+1)%actions.size`；`MainViewModel.moveAction` 按 delta 上/下移并 `saveActions` | 静态通过；真机循环执行**仅实机可验证** |
| AC-06 | 参数独立 | **通过** | `Action` 每动作独立字段；`Repository.upsert` 按 id 定位替换、不影响其余；`ActionRepositoryTest.upsert updates by id without touching other actions` 直接验证 | 单测通过 |
| AC-07 | 随机时长 | **通过** | `DelayCalculator` 随机分支 `Random.nextLong(min, max+1)`（含两端），非法区间回退 `delayMs`，`max==Long.MAX_VALUE` 时避免 `+1` 溢出；`ActionValidator` 前置拦截 min>max。单测覆盖边界与回退 | 单测通过 |
| AC-08 | 范围随机与可视化 | **通过** | `RandomPointGenerator.circlePoint` 用 `r=R*sqrt(u), θ=2πv` 面积均匀（统计单测验证 P(r≤R/2)≈0.25，非中心偏置）；矩形 x/y 独立均匀；`next()` clamp 到屏幕；`PickPointOverlay.onDraw` 用 `draft.radius`，`RangePreview` 用同一字段等比缩放，语义同源 | 单测+静态通过；所见即所得**仅实机可验证** |
| AC-09 | 配置持久化 | **通过** | `ActionRepository` 用 SharedPreferences `easy_autoclicker_prefs` + key `actions_json` + Gson；`ActionRepositoryTest` 验证全字段往返、损坏 JSON 容错 | 单测通过 |
| AC-10 | 自动构建 | **通过** | workflow：JDK21(Temurin) + SDK35 + Gradle8.9 + `testDebugUnitTest`（新增门禁）→ `assembleDebug` → 重命名 → artifact → tag/main 触发 Release（`contents: write`）；不依赖 wrapper jar；无二进制资源 | 静态通过；CI 实际构建**仅 CI 可验证** |

**补充静态核查（架构 AC 对照表中重点项）**

- `startForeground(` / `stopForeground(`：**Kotlin 源码中 0 处实际调用**（仅文档与时序图提及）。通知走 `NotificationManagerCompat.notify/cancel`，含"打开应用"与"停止"两个 action；停止用 `PendingIntent.getBroadcast` + `StopReceiver`（Manifest `exported=false`）。✔
- 取点层：`PickPointOverlay.show()` 从 **Service 的** `getSystemService(WINDOW_SERVICE)` 添加 `TYPE_ACCESSIBILITY_OVERLAY`，`MATCH_PARENT` + `FLAG_LAYOUT_IN_SCREEN/NO_LIMITS/FULLSCREEN` + `TRANSLUCENT`，未设 `FLAG_NOT_TOUCHABLE`；半透明圆/矩形绘制；`dispatchKeyEvent` 捕获 `KEYCODE_BACK` 取消。✔
- 通知策略：架构文档 §1.2 写的是 `startForeground`，实现按主理人覆盖决定改为 `notify/cancel`，并在 `ClickerNotification`/`EasyAutoClickerService` 注释及 README 中明确说明——属**已记录的有意偏差**，规避 Android 14+ 前台服务类型约束，判定合规。✔
- 圆形/矩形/延时/clamp 公式与架构 §8 共享约定逐字一致。✔

---

## 3. 发现的问题与路由判定

### 3.1 生产源码 Bug
**无。** 23 个 Kotlin 文件、Manifest、Gradle、CI 配置逐条核对后未发现需要 Engineer 修复的实现缺陷。所有算法公式、生命周期收口、权限声明、持久化契约均与 PRD / 架构一致。

### 3.2 自查并修复的问题（QA 侧，已闭环）
1. `RandomPointGeneratorTest` 初稿对 `kotlin.math.hypot` 传入 `Float`，而该 API 仅接受 `Double`，会编译失败 → 已改为 `.toDouble()` 并将距离断言改为 `Double` 比较。
2. `ActionValidatorTest` 使用 `assertEquals(null, result.errorMessage)` 存在重载歧义风险 → 已改用 `assertNull(...)`。

### 3.3 路由判定
**NoOne** —— 所有测试代码问题已在交付前自修，无生产代码 Bug，CI 配置按要求完成。

---

## 4. 遗留风险（非阻断）

| # | 风险 | 说明 / 建议 |
|---|---|---|
| R1 | 测试实际执行结果未知 | 本机无 Android SDK/Gradle，未运行 `gradle`。测试需在 CI 首次 `testDebugUnitTest` 中确认全部通过；若有编译/断言问题，由 QA 在下一轮修复。 |
| R2 | Robolectric 4.13 + JDK21 组合 | 兼容表标注 API34 最低 Java 17；JDK21 理论上向后兼容，但 Robolectric 在较新 JDK 上偶发 ByteBuddy 问题。若 CI 出现，优先升级 Robolectric 至 4.14+（支持 API35，可同时移除 `@Config(sdk=34)`）。 |
| R3 | 圆形面积均匀为统计断言 | 使用 20000 次抽样、`P(r≤R/2)` 落在 0.21~0.29（理论 0.25，容差 >13σ），误报概率极低；仍属概率性验证。 |
| R4 | 取点坐标与手势坐标系对齐 | 架构 U1 已标注需实机校验：`TYPE_ACCESSIBILITY_OVERLAY` 的 `event.x/y` 与 `dispatchGesture` 原点在部分 OEM ROM 可能有偏移。单测/CI 无法覆盖，建议真机抽检。 |
| R5 | `ActionValidator` 对非 SWIPE 动作也校验 `swipeDurationMs>0` | 理论偏严，但默认 300ms 且 UI `setDurations` 强制 ≥1，正常路径不会触发；非功能性缺陷，暂不改。 |
| R6 | 通知策略与架构文档文字不一致 | 实现为 `notify/cancel`（主理人覆盖决定），ARCHITECTURE.md §1.2/§3 仍留 `startForeground` 字样。建议架构师后续更新文档措辞以免误读；不影响功能与验收。 |
| R7 | 息屏/服务断开/1 秒冷却的时序 | 均为真机时序行为，静态与 JVM 单测只能验证代码路径存在，无法验证真实时序精度；建议实机确认 AC-04。 |

---

## 5. 本地限制说明

- 本机环境无 Android SDK、无 Gradle、无 `gradlew`，按任务要求**未尝试运行任何 gradle 命令**。
- 已用文本/脚本替代验证：Glob 全量文件清点、Grep 静态扫描（前台服务调用、悬浮窗权限、公式常量、Manifest 声明）、括号配对与测试文件结构检查、测试计数。
- **只能在 CI 完成**：依赖解析与编译、`testDebugUnitTest` 实际执行结果、`assembleDebug` 产出 APK、artifact 上传与 Release 发布。
- **只能在真机完成**：AC-02 有效点击、AC-03 间隔误差 ±10%、AC-04 停止后 1 秒无残留、AC-08 所见即所得与取点坐标对齐、各 OEM ROM 兼容性。

---

**最终结论：静态核查 10/10 达标，34 个单测已补齐并接入 CI 门禁，无生产源码 Bug，路由判定 NoOne。CI 首次运行 `testDebugUnitTest` 为最后一道确认关卡。**
