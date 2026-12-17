# EasyAutoClicker

免 root 的安卓屏幕自动点击 / 滑动辅助工具。基于系统无障碍服务（`AccessibilityService`）派发手势，不需要 root、不需要悬浮窗权限。

## 功能

- **定点定时连点**：设置坐标与间隔，持续点击。
- **多点序列**：按添加顺序循环执行多个动作，支持上移 / 下移排序。
- **滑动手势**：设置起点、终点与滑动时长。
- **随机区域点击**：圆形（面积均匀）或矩形范围内随机落点。
- **每个动作独立参数**：延时、随机延时区间、点击 / 滑动时长、范围大小均可单独配置。
- **范围可视化**：调节范围时以半透明圆 / 矩形实时预览，所见即所得。
- **屏幕取点**：从无障碍服务添加 `TYPE_ACCESSIBILITY_OVERLAY` 全屏覆盖层取点，无需 `SYSTEM_ALERT_WINDOW` 权限。
- **配置持久化**：SharedPreferences + Gson 本地保存，重启后自动恢复。
- **一键启停**：常驻通知显示运行状态，通知栏可直接停止；服务断开或息屏会自动停止。

## 使用

1. 安装 APK 后打开应用，点击「去系统设置开启」，在系统无障碍设置中找到 **EasyAutoClicker** 并开启。
2. 返回应用，状态显示「已就绪」后点击「添加动作」。
3. 选择动作类型（点击 / 随机点击 / 滑动），点击「在屏幕上取点」获取坐标；滑动类型需要分别取起点与终点。
4. 按需调整范围、延时与时长，返回列表后可继续添加更多动作。
5. 点击「开始」运行；点击「停止」或通知栏「停止」随时终止（停止后 1 秒内不再派发手势）。

默认参数：点击时长 100 ms、滑动时长 300 ms；随机延时为区间内均匀取值（含两端）。

## 权限与隐私

- 仅申请无障碍服务权限（`BIND_ACCESSIBILITY_SERVICE`）与 Android 13+ 通知权限。
- `canRetrieveWindowContent=false`：**不读取任何窗口节点、屏幕文字或输入内容**。
- 不联网、不上传、不采集；所有配置只保存在本机 `easy_autoclicker_prefs`。
- 不使用 `SYSTEM_ALERT_WINDOW`；取点层使用系统为无障碍服务保留的 `TYPE_ACCESSIBILITY_OVERLAY`。
- 通知不使用前台服务（`startForeground`），因此不触发 Android 14+ 前台服务类型约束。

## 构建

本机无需 Android SDK / Gradle；由 GitHub Actions 云端构建。push 到 `main` 后，工作流会：

1. 使用 JDK 21（Temurin）+ Android SDK 35 + Gradle 8.9；
2. 执行 `gradle --no-daemon assembleDebug`；
3. 将产物重命名为 `EasyAutoClicker-v0.1.0-debug.apk`，作为 Artifact 上传并发布到 `v0.1.0` Release。

本地如需构建，请自行准备 Android SDK Platform 35 / Build-Tools 35.0.0 与 Gradle 8.9，然后运行：

```bash
gradle --no-daemon assembleDebug
```

输出位于 `app/build/outputs/apk/debug/app-debug.apk`（debug 默认签名，可直接安装）。

技术栈：Kotlin 2.0.20、Jetpack Compose（BOM 2024.10.00）+ Material 3、AGP 8.6.1、minSdk 26 / targetSdk 35。

## 免责声明

请遵守应用所在平台与相关游戏 / 网站的使用条款，仅在你有权自动化的界面上使用。作者不对因使用本软件导致的账号封禁、数据损失或任何其他后果负责。

## 许可证

[MIT License](LICENSE) © 2026 Grassyi
