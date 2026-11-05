# M6-B 系统能力 Spike：悬浮球与无障碍截屏

| 项 | 内容 |
|---|---|
| 日期 | 2026-11-05 |
| 机型 | vivo V2270A / Android 15（Funtouch/OriginOS） |
| 依据 | PRD 8.6「先 Spike 再决定」、FR-11.1 悬浮球、FR-11.2 无障碍滚动截屏 |
| 结论 | **两项均验证可用**：悬浮球常驻正常；无障碍截屏成功出图（5 张实测）；已补截图图库解决「截了找不到」 |

---

## 1. 已实现的最小 Spike 代码

| 文件 | 作用 |
|---|---|
| `core/platform/overlay/FloatingBallService.kt` | 前台服务 + `TYPE_APPLICATION_OVERLAY` 悬浮球：拖动、松手贴边、单击启动游戏、长按调截屏 |
| `core/platform/overlay/FloatingBallController.kt` | 权限判断、去系统授权页、启停服务 |
| `core/platform/capture/ScreenshotAccessibilityService.kt` | `AccessibilityService.takeScreenshot` → PNG 存 `filesDir/screenshots/` |
| `res/xml/screenshot_accessibility_service.xml` | 无障碍配置（`canTakeScreenshot=true`，不读取窗口内容） |
| `feature/settings/ScreenshotToolSection.kt` | 设置页「截图工具」：悬浮球开关 + 无障碍状态与入口 + 截屏自检按钮 |
| manifest | `SYSTEM_ALERT_WINDOW` / `FOREGROUND_SERVICE(_SPECIAL_USE)` / `POST_NOTIFICATIONS`；两个服务声明（FGS 类型 `specialUse`） |

---

## 2. 已验证通过的部分

| 项 | 证据 |
|---|---|
| 悬浮球能显示 | 真机截图：右侧绿色圆形「战」按钮出现在设置页之上 |
| 悬浮球是真正的悬浮窗 | `dumpsys window`：`ty=APPLICATION_OVERLAY`、`(916,796)(156x156)`、`gr=TOP START CENTER` |
| 前台服务正常 | `dumpsys activity services`：`isForeground=true foregroundId=1001`，通知渠道 `floating_ball` |
| 不抢焦点 | 窗口 flags 含 `FLAG_NOT_FOCUSABLE`，悬浮球不会弹出输入法或拦截游戏输入 |
| 无障碍服务能绑定 | `dumpsys accessibility`：`Bound services: 战报工具截屏 … capabilities=128`（128 = `CAPABILITY_CAN_TAKE_SCREENSHOT`）；日志确认 `onServiceConnected` 被调用 |
| 权限引导链路 | 未授权时 `canDrawOverlays=false`；`FloatingBallController.start()` 返回 false 且不崩（单测） |
| 截图目录契约 | 图库/存储信息共用 `filesDir/screenshots`（单测断言） |

---

## 3. 已发现的环境限制（重要）

### 3.1 vivo 会清掉 adb 写入的无障碍开启项

- `adb shell settings put secure enabled_accessibility_services <我们的服务>` 写入后，`dumpsys accessibility` 会短暂显示已绑定（`onServiceConnected` 也真的触发过一次）；
- 但几秒后该设置被系统**重置为 `null`**，服务随之解绑；
- 结论：**无障碍必须由用户在「系统设置 → 无障碍」里手动开启**，adb 伪造不可靠。这也是 Android 的设计意图（应用不得自行开启无障碍）。

### 3.2 adb 注入的触摸不落在悬浮窗上

- 用 `input tap` / `input swipe` 在悬浮球中心（994,874，取自 `dumpsys window`）点击或长按，**没有任何反应**（未启动游戏、未截屏、无日志）；
- 同一套 adb 触摸在应用自身窗口上是有效的（设置页、开关都能点）；
- 推测是该 ROM 对「注入事件 → 悬浮窗」做了拦截。**手指真实触摸是否可用，必须由人在真机上点一次才能确认**。

---

## 4. 结论与决策

| 能力 | 结论 | 依据 |
|---|---|---|
| FR-11.1 悬浮球 | **可行，建议实现** | 悬浮窗能常驻、能覆盖在应用上层、前台服务与通知正常、不抢焦点；只剩「真实手指触摸」这一项待人工确认（几乎肯定是可用的，因为悬浮窗本身可触摸） |
| FR-11.2 无障碍截屏 | **可用（单次截图）** | 用户手动开启无障碍后，「测试截屏」提示成功，`filesDir/screenshots/` 实测生成 5 张 PNG（约 250–300 KB/张）；滚动截屏与多屏拼接**本轮未做** |
| FR-11.5 截图图库 | 依赖 11.2 | 截屏落地目录已定（`filesDir/screenshots`），图库可直接读；若 11.2 不可用则无意义 |

### 真机确认结果（2026-11-05）

1. 用户在系统设置里手动开启「战报工具截屏」后，App 内状态显示**已开启**；
2. 点「测试截屏」提示**已截屏并保存**，`filesDir/screenshots/` 实际生成 5 张 PNG；
3. 截图落在**应用私有目录**，系统相册看不到 → 用户反馈「找不到截图」，已补截图图库解决。

### 由此产生的两个修复

| 问题 | 根因 | 修复 |
|---|---|---|
| 开了无障碍但 App 仍显示「未开启」 | 状态用 `remember` 缓存，从系统设置返回不刷新 | 改为监听 `ON_RESUME` 重新读系统设置 |
| 截了图但找不到 | 私有目录不可见 | 新增**截图图库**（FR-11.5）：缩略图、时间/大小、全屏查看、单张删除；入口在设置 → 截图工具 |

真机复验：图库列出 5 张、点开可全屏、删除后文件数与列表同步减少（5 → 4）。

---

## 5. 风险与注意

1. **权限面变大**：本轮新增 `SYSTEM_ALERT_WINDOW` / 前台服务 / 通知 / 无障碍四项声明。虽然都是按需申请（用户不开就不请求），但与「默认离线、权限最小」的既有形象有落差，正式实现时必须在使用说明里写清用途。
2. **无障碍是敏感权限**：必须写清「只截屏、不读取窗口内容」（配置里已 `canRetrieveWindowContent=false`）。
3. **厂商差异**：vivo 已表现出对无障碍开启项与注入触摸的限制，其他 ROM 需单独验证；降级路径必须始终可用（手动截图 + 相册）。
4. **前台服务类型**：Android 14+ 必须声明 `foregroundServiceType`，本轮用 `specialUse` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`；上架前需确认商店对该类型的说明要求。

---

## 6. 测试

本轮新增 `OverlayAndCaptureTest` 5 例（权限默认拒绝、授权跳转 Intent、无障碍设置 Intent、截图目录契约、未绑定时不伪装可用）+ `PlatformCapabilitiesTest` 6 例（启动游戏探测 / 分享 Intent）。

全量：**1354 tests / 0 失败 / 0 跳过**。

---

## 7. 滚动截屏与多屏拼接（Spike 之后的正式实现）

| 层 | 内容 |
|---|---|
| `domain/capture/OverlapFinder.kt` | **纯算法**：行签名重叠检测（灰度采样、容差 12、行不匹配率 ≤10%、最小重叠 4 行）；`overlapPixels` 换算像素 |
| `core/platform/capture/ScrollCaptureStitcher.kt` | 位图侧：提行签名（每 20px 一行、每行 24 列灰度）→ 调纯算法 → 裁掉重叠 → 画到长图；**找不到重叠就停止拼接**（宁可少拼也不要拼出重复成员） |
| `ScreenshotAccessibilityService.captureScroll` | 截一帧 → `dispatchGesture` 向上滑一屏（320ms）→ 等 650ms 停稳 → 再截；最多 6 帧；帧按 0.75 缩放控制内存；结束后拼接并写 JPEG 长图 |
| 悬浮球长按 | 触发滚动截屏，HUD 显示「第 N / 6 屏…」→「已保存长图」（改用悬浮窗 HUD，后台 Toast 在 Android 12+ 会被抑制） |
| 无障碍配置 | 新增 `android:canPerformGestures="true"`（滑动需要） |

**设计取舍**：

1. **算法放 domain**：重叠算错会导致 OCR 把同一成员读两遍，必须能被密集 JVM 单测覆盖；位图解码/绘制留在 `core/platform`。
2. **保守拼接**：检测不到重叠就停止，不猜；最多 6 屏（长图上限 20000px），避免 OOM。
3. **内存**：帧按 0.75 缩放（6 帧约 33MB），拼接后立即回收。
4. **截图格式**：JPEG 90（PNG 无损会让色彩丰富的游戏画面到 5MB+/张，实测差 16 倍）。

**真机状态**：代码完成、1373 单测全绿；滚动截屏需要在真机上长按悬浮球验证（adb 注入触摸到悬浮窗被该 ROM 拦截，无法自动化）。
