# 04 · 布局与适配只读审查（Layout / Adaptation Audit）

> **修复状态（2026-11-07 00:05 更新）**：P1 全部 8 条已修——LA-01（原图预览 `safeDrawingPadding`）、
> LA-02（7 处输入弹层 `imePadding`，含批量更新全屏 Dialog）、LA-03（操作条改 Column 兄弟节点）、
> LA-04（步骤条 `heightIn`）、LA-05（<360dp 也用紧凑月份）、LA-06（`reset()` 加 try/finally）、
> LA-07（9 处浮层统一 `surfaceElevated`）、LA-08（数字 `overflow=Ellipsis` / 冲突行 2 行 / 头部指标 `Clip`）。
> P2 已修：LA-11（4 胶囊 48dp 热区）、LA-12（9 个无 key item 全部补齐）、LA-23（首页标题 overflow）。
> 未动：LA-09（nav inset 余量，需真机量）、LA-13/14/15/18（320dp+200% 组合优化）、LA-10（RoleChip 热区）、
> LA-19~22（P3 怀疑项，按报告要求需真机先确认）。

> **审查日期**：2026-11-06 · **代码基线时间**：23:36 CST
> **方式**：只读 `grep` / `read`；**未跑 gradle**（避免抢 flock）、未改任何源码（本文件除外）。
> **基线**：`docs/UI-DESIGN-SPEC.md`（文件头 v2.0，正文已含 v2.1 条款）、`app/build.gradle.kts`（`targetSdk = 35` / `minSdk = 30`）、`app/src/main/AndroidManifest.xml`（`windowSoftInputMode="adjustResize"`）、`app/src/main/res/values{,-night}/themes.xml`（透明状态栏/导航栏）。
> **范围**：`app/src/main/java/com/cocwar/next/` 全部 Kotlin 文件（317 个），重点 `feature/` 与 `core/ui/`。
> **框架事实**（已核对 AndroidX 源码，非推测）：
> - M3 `ScaffoldDefaults.contentWindowInsets = WindowInsets.systemBarsForVisualComponents`，其 Android 实现为 `systemBars.union(displayCutout)`，**不含 IME**。见 [SystemBarsDefaultInsets.android.kt](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/compose/material3/material3/src/androidMain/kotlin/androidx/compose/material3/internal/SystemBarsDefaultInsets.android.kt)。
> - `ScaffoldLayout` 中 `contentPadding.top = if (topBarPlaceables.isEmpty()) insets.top else topBarHeight`，`contentPadding.bottom = bottomBarHeight ?: insets.bottom`。见 [Scaffold.kt](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Scaffold.kt)。
> - `SwipeToDismissBoxState.reset()` = `anchoredDraggableState.animateTo(Settled)`，**动画被中断会抛 `CancellationException`**。见 [SwipeToDismissBox.kt](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SwipeToDismissBox.kt)。
> - `ModalBottomSheet` 的 `contentWindowInsets` 默认**已处理 IME**；`AlertDialog` 无此能力。见 [ModalBottomSheet.kt](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/ModalBottomSheet.kt)。
> - `windowInsetsPadding` 会 `consumeWindowInsets`，祖先已消费的 inset 不会重复叠加。见 [WindowInsetsPadding.kt](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/compose/foundation/foundation-layout/src/commonMain/kotlin/androidx/compose/foundation/layout/WindowInsetsPadding.kt)。

⚠️ **并发说明**：本仓库在 22:52–23:05 期间被另一路工作修改（`imePadding()`、`fontScale` 自适应底栏、`formatMonthCompact`、星数口径脚注、`RosterList` 单行滑动锁）。本报告以 **23:36 现场 grep/read 结果**为准，已把这些修复计入「已做对、不要改」，**不把已修项重复报为缺陷**。与 [05-visual-audit.md](05-visual-audit.md)、[06-ui-audit-2026-11.md](06-ui-audit-2026-11.md) 不重复：本篇只覆盖**布局 / 适配 / insets / 滚动 / 触控**，不评视觉一致性与配色装饰。

---

## 0. 结论 + 严重度统计

v2.0 的静态布局骨架（一层白卡 + 1px 线、`heightIn` 行高、`tnum` + `widthIn(min)` 数字列、5 槽底栏、非浮层式操作条）已经稳。剩余问题全部集中在**动态条件**：键盘、系统字体 200%、320dp、edge-to-edge 下 Dialog 窗口、以及滑动动画中断的时序。

| 严重度 | 条数 | 含义 |
| --- | --- | --- |
| **P0 阻断** | **0** | 本轮 23:27 已修完唯一 P0（`font_scale=2.0` 月份胶囊/底栏/按钮文字），见 §5 已做对清单 |
| **P1 应修** | **8** | LA-01～LA-08，均有确定代码证据，影响功能可达性或数据可读性 |
| **P2 打磨** | **10** | LA-09～LA-18，确定违反但影响面可控 |
| **P3 观察** | **5** | LA-19～LA-23，需真机/横屏/特定 ROM 才能确认，不判缺陷 |
| 合计 | **23 条** | 其中【确定】18 条 /【怀疑】5 条 |

**最严重 3 条**：LA-01（全屏原图 Dialog 完全无 insets，关闭/翻页按钮落在状态栏与手势区）、LA-03（云端设置长表单固定操作条在 200% 字号下遮住最后一块字段）、LA-06（左滑 `reset()` 被中断后确认态永久卡死）。

**一句话**：`WarToolApp` 的「零 insets 分层」思路本身正确，但只覆盖到了**页面级 Scaffold**；所有 `Dialog` 窗口、以及固定 26dp 高度的步骤条，都还在分层之外。

---

## 1. P1 · 应修（8 条）

### LA-01 · P1 ·【确定】· `feature/imports/ImportSourceImages.kt:158-239`
- **复现条件**：导入页预览 → 点「原图对照」缩略图进入 `SourceImageViewer`；targetSdk 35 + `enableEdgeToEdge()` 下任意带刘海/手势条的机型；浅色或深色均可。
- **现象**：`Dialog(usePlatformDefaultWidth = false)` 内是 `Surface(fillMaxSize())` + **裸 `Column`**，既没有 `Scaffold`，也没有任何 `statusBarsPadding()` / `navigationBarsPadding()` / `safeDrawingPadding()`。顶部「第 N / 共 M 张 + 关闭」`Row`（:167-185）画在状态栏底下；底部「上一张 / 下一张」`TextButton` `Row`（:211-235）画在系统手势区里，与 Home Bar 抢占点击。对比同仓库 `ScreenshotGalleryViewer.kt:52` 的 `FullScreenImage` 和 `RosterBatchUpdateDialog.kt:83`，二者都在 Dialog 里套了 `Scaffold`，能拿到 `contentWindowInsets`；**唯独此处漏了**。
- **建议修法**：把 `SourceImageViewer` 的 `Column` 换成像 `FullScreenImage` 一样的 `Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { AppTopBar(title = 计数文案, onNavigateBack = onDismiss) })`，把「上一张/下一张」放进 `bottomBar`；或最小改动给根 `Surface` 加 `Modifier.safeDrawingPadding()`（`androidx.compose.foundation.layout.safeDrawingPadding`），底部按钮行追加 `navigationBarsPadding()`。计数文案不要再用 `:175` 的 `Modifier.weight(1f)` 裸 `Text` 当标题。
- **证据**：
  ```
  ImportSourceImages.kt:158  Dialog(onDismissRequest = onDismiss,
  ImportSourceImages.kt:160  properties = DialogProperties(usePlatformDefaultWidth = false))
  ImportSourceImages.kt:162  Surface(modifier = Modifier.fillMaxSize(), color = ...background)
  ImportSourceImages.kt:166  Column(modifier = Modifier.fillMaxSize()) { ... }
  $ grep -rn "safeDrawingPadding\|statusBarsPadding\|navigationBarsPadding" app/src/main/java/  → 仅 AppBottomBar.kt:98 一处
  ```

### LA-02 · P1 ·【确定】· 7 处含输入框的 `AlertDialog`（清单见证据）
- **复现条件**：弹开任一「带 `OutlinedTextField` 的 AlertDialog」并聚焦输入框；`enableEdgeToEdge()` 下 `adjustResize` 不再自动抬升 Dialog 窗口，必须靠 Compose `imePadding()`。
- **现象**：4 个**页面级** Scaffold 已在 23:27 加了 `imePadding()`（见 §5），但 `AlertDialog` 是**独立 Dialog 窗口/独立 ComposeView root**，祖先 Scaffold 的 insets 传不进去；M3 `AlertDialog` 又不像 `ModalBottomSheet` 那样默认消费 IME。结果输入框与「确定/取消」按钮被软键盘压住，`OutlinedTextField` 的 `supportingText` 错误提示看不见。
- **建议修法**：给这些 `AlertDialog` 的 `modifier`（或 `text = { Column(Modifier.imePadding()) {...} }`）加 `androidx.compose.foundation.layout.imePadding()`；`text` 槽本来就有 `verticalScroll(rememberScrollState())` 的（如 `RosterDialogs.kt:58`、`StatsMemberBreakdownDialog.kt:56`），直接在 `Column` 上补即可，注意**只加一处**避免双份。更彻底的做法是统一抽一个 `AppFormDialog` 公共组件（对齐 `ConfirmDialog`），内部固定 `imePadding()` + `safeDrawingPadding()`。
- **证据**（`grep -rln "OutlinedTextField" feature/ | xargs grep -ln "AlertDialog("`）：
  ```
  feature/roster/RosterDialogs.kt:47,61        加人（minLines=3）
  feature/roster/RosterBatchUpdateDialog.kt:192,202  批量更新（全屏 Dialog + Scaffold，:83 的 Scaffold 无 imePadding）
  feature/identity/IdentityDangerDialogs.kt:49,165    改名 / 合并
  feature/eventdetail/EventDetailDialogs.kt:161,278    改战报名 / 改成员名
  feature/eventdetail/EventDetailEditDialogs.kt:53,160 身份纠正 / 编辑进攻
  feature/backup/BackupImportDialogs.kt:32        清空后导入确认输入框
  $ grep -rn "imePadding" app/src/main/java/ | sort
    → 只有 CloudOcrSettingsScreen.kt:108 / RosterScreen.kt:162 / IdentityScreen.kt:121 / ImportContent.kt:90 四处，全在页面级 Scaffold
  ```

### LA-03 · P1 ·【确定】· `feature/cloudsettings/CloudProfileEditorPage.kt:63, 119-125, 255-284`
- **复现条件**：云端 OCR → 新增/编辑供应商 → 系统字号 200%（或 ≥150%）→ 滚到表单最底部。
- **现象**：`LazyColumn` 底部预留写成常量 `bottom = sizes.buttonHeight + spacing.x6 = 48 + 24 = 72.dp`，而 `CloudEditorActionBar` 的真实高度是 `SectionDivider(1dp) + 2 × spacing.x3(12dp) + Button(heightIn(min = 48dp))`。字号 200% 时 `labelLarge` 14sp→28sp、行高 20sp→40sp，加上 `PrimaryButton` 的 `contentPadding(vertical = spacing.x3 = 12dp)` 共 24dp，按钮实际被 `heightIn` 撑到 **64dp**，操作条变成 **88dp**；`contentPadding.bottom` 仍是 72dp → **最后一块内容（`profile-actions`：设为当前 / 删除供应商）被浮层操作条盖住约 16dp**。`CloudEditorActionBar` 用 `Modifier.align(Alignment.BottomCenter)` 叠在 `LazyColumn` 上，属于真正的浮层，不像 `ImportPreviewPane` / `BackupImportPreviewPane` 的 `Column { LazyColumn(weight(1f)); ActionBar }` 是兄弟节点。
- **建议修法**：用 `BoxWithConstraints` / `onSizeChanged` 把操作条实测高度写进 `contentPadding.bottom`；或最简单——把 `CloudEditorActionBar` 从 `Box` 浮层改成 `Column { LazyColumn(Modifier.weight(1f)); CloudEditorActionBar(...) }`（与 `ImportPreviewPane.kt:58-123` 完全同构），`LazyColumn` 的 `contentPadding.bottom` 保留 `spacing.x3` 即可。若必须保留浮层：`bottom = sizes.buttonHeight * LocalDensity.current.fontScale.coerceAtMost(1.3f) + spacing.x6 + spacing.x3`，并在操作条 `Surface` 上补 `navigationBarsPadding()`（见 LA-01 同源问题）。
- **证据**：
  ```
  CloudProfileEditorPage.kt:63   bottom = sizes.buttonHeight + spacing.x6,   // 72dp 常量
  CloudProfileEditorPage.kt:120  modifier = Modifier.align(Alignment.BottomCenter),
  CloudProfileEditorPage.kt:264  .padding(horizontal = ..., vertical = spacing.x3),
  PrimaryButton.kt:53            .heightIn(min = sizes.buttonHeight)   // 会被 40sp 文字撑高
  PrimaryButton.kt:63            contentPadding = PaddingValues(horizontal = spacing.x5, vertical = spacing.x3)
  ```

### LA-04 · P1 ·【确定】· `feature/imports/ImportStepTrail.kt:81` / `feature/backup/BackupStepTrail.kt:97`
- **复现条件**：系统字号 200%，进入导入页（任意状态）或数据管理的导出/导入流程页。
- **现象**：两处 `Row` 都写死 `.height(sizes.chipHeight)` = **26dp 硬约束**（非 `heightIn`）。行内是 `labelSmall`（11sp→22sp，行高 15sp→30sp）的步骤文字，和 `Box.size(sizes.iconLarge = 24dp)` 圆形里 `CocWarNumericStyles.label`（14sp→28sp）的序号。30sp 文字被量进 26dp 的 `Row`，**上下被裁**；序号圆点与文字基线错位。项目里其它所有行高都用了 `heightIn(min = ...)`，只有这两处漏了。
- **建议修法**：`.height(sizes.chipHeight)` → `.heightIn(min = sizes.chipHeight)`，并给两个 `Text` 补 `softWrap = false`；序号 `Box` 改 `Modifier.sizeIn(min = sizes.iconLarge)` 或按 `LocalDensity.current.fontScale` 缩放。步骤条语义合并（`:82` / `:98` 的 `mergeDescendants`）保持不变。
- **证据**：
  ```
  $ grep -rn "\.height(sizes\.\|\.height(LocalCocWarSizes" app/src/main/java/
  feature/imports/ImportStepTrail.kt:81:   .height(sizes.chipHeight)
  feature/backup/BackupStepTrail.kt:97:    .height(sizes.chipHeight)
  core/ui/components/AppBottomBar.kt:104:  .height(barHeight)   // 已按 fontScale 缩放，不算
  ImportStepTrail.kt:93   .size(sizes.iconLarge)  // 24dp 内放 28sp 数字
  ImportStepTrail.kt:108  Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = Ellipsis)
  ```

### LA-05 · P1 ·【确定】· `feature/stats/StatsFilterBar.kt:61-83` / `feature/eventlist/EventListFilterBar.kt:47-70`
- **复现条件**：**320dp 宽 + fontScale = 1.0**（不需放大字号）；统计页或战报列表页。
- **现象**：第一排是 `FilterChip("部落战") + FilterChip("联赛") + AssistChip("2026年11月" + 下拉图标)`，`horizontalArrangement = spacedBy(spacing.x2)`，**没有 `weight`、没有 `horizontalScroll`、没有换行**。320dp 下可用宽度 = 320 − 2×`pageHorizontalPadding(16)` = 288dp；按 M3 Chip 默认内边距估算：两个 FilterChip ≈ 92 + 76dp，月份 AssistChip ≈ 160dp（8 个全角字符 × 14sp + 16dp 图标 + 32dp padding），加 2×8dp 间距 ≈ **344dp > 288dp** → 末位月份胶囊被挤出屏幕右缘/被裁，用户看不到也点不到「选月份」。23:27 的 `formatMonthCompact` 只在 `fontScale > 1.15` 时降级，**320dp + 1.0 字号仍用长文案**，因此该修复不覆盖本条。
- **建议修法**：第一排改 `Row(Modifier.horizontalScroll(rememberScrollState()))`（保留单行、可横滑看到月份），或把月份 `AssistChip` 的 label 在 `LocalConfiguration.current.screenWidthDp < 360` 时也切到 `formatMonthCompact`，并给两个 FilterChip 各 `Modifier.weight(1f, fill = false)`。更稳的是两行化：类型胶囊一行、`AssistChip` 独占右对齐一行（与 §4.1.2「两行」不冲突，只是把第一行拆开）。
- **证据**：
  ```
  StatsFilterBar.kt:61  Row(modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = spacing.x1),
  StatsFilterBar.kt:66      verticalAlignment = CenterVertically, horizontalArrangement = spacedBy(spacing.x2))
  StatsFilterBar.kt:68  WarTypeChip("部落战") ; :73 WarTypeChip("联赛") ; :78 StatsMonthChip(...)
  EventListFilterBar.kt:64  Spacer(modifier = Modifier.weight(1f))   // 空间不足时缩到 0，救不了溢出
  DateTimeFormat.kt:33   formatMonth(year, month) = "${year}年${month}月"   // "2026年11月"
  StatsFilterBar.kt:141  if (LocalDensity.current.fontScale > 1.15f) formatMonthCompact(...)  // 只看字号，不看屏宽
  ```

### LA-06 · P1 ·【确定】· `feature/roster/RosterList.kt:120-141` / `feature/eventlist/EventListItems.kt:122-140`
- **复现条件**：左滑一行越过 56dp 阈值触发 `confirmValueChange` → 在 `reset()` 回弹动画**尚未结束**时，手指立刻再按住同一行或另一行继续拖（连续快速滑动、或用户改主意猛地回拖）。
- **现象**：`LaunchedEffect(pendingConfirm)` 的顺序是 `onRequestRemove()` → `dismissState.reset()` → `pendingConfirm = false` → `onSwipeEnd()`。`reset()` 是 suspend `animateTo(Settled)`，源码明确「动画被中断会抛 `CancellationException`」。一旦被新手势打断，异常从 `LaunchedEffect` 抛出，后面两行**永远不执行**：`pendingConfirm` 永远为 `true`（该行的 effect 不会再以同一 key 重启），`onSwipeEnd()` 不触发 → `swipingMemberId` 一直被占 → **其余 49 行的 `enableDismissFromEndToStart = false`，整张花名册左滑功能卡死，且该行停在滑开状态露出红色删除背景**。`EventListItems.kt:134-140` 是同样的三行结构，且**没有** `swipingMemberId` 锁、`onSwipeEnd()` 兜底都没有，卡死后连复位入口都没有。23:05 加的单行锁只解决了「多行同时滑开」，没解决这个时序缺口。
- **建议修法**：把复位与清状态放进 `try/finally`，保证 `pendingConfirm = false`、`onSwipeEnd()` 一定执行：
  ```kotlin
  LaunchedEffect(pendingConfirm) {
      if (!pendingConfirm) return@LaunchedEffect
      onRequestRemove()
      try { dismissState.reset() } finally {
          dismissState.snapTo(SwipeToDismissBoxValue.Settled) // 动画被打断时强制归位
          pendingConfirm = false
          onSwipeEnd()
      }
  }
  ```
  同时 `confirmValueChange` 里不要置 `pendingConfirm = true` 后还返回 `false` 让 state 停在半开锚点；改为 `LaunchedEffect(dismissState.settledValue)` + `onDismiss` 回调驱动（M3 1.3.2 的 `SwipeToDismissBox(onDismiss = ...)` 已是稳定 API，`confirmValueChange` 已标 `@Deprecated`），从根上移除布尔中间态。战报列表同步改。
- **证据**：
  ```
  RosterList.kt:123  if (value == EndToStart) { pendingConfirm = true; onSwipeStart(); false }
  RosterList.kt:134  LaunchedEffect(pendingConfirm) { if (pendingConfirm) {
  RosterList.kt:136      onRequestRemove()
  RosterList.kt:137      dismissState.reset()        // 可抛 CancellationException
  RosterList.kt:138      pendingConfirm = false      // 抛异常后不可达
  RosterList.kt:139      onSwipeEnd()                // 抛异常后不可达 → swipingMemberId 永久占用
  RosterList.kt:146  enableDismissFromEndToStart = swipingEnabled
  EventListItems.kt:134-140  同一三行结构，无 try/finally、无锁、无 onSwipeEnd
  SwipeToDismissBox.kt (AOSP): "suspend fun reset() = anchoredDraggableState.animateTo(Settled)"；
                              "will throw CancellationException if the animation is interrupted"
  ```

### LA-07 · P1 ·【确定】· `core/ui/components/ConfirmDialog.kt:52`、`core/ui/components/MonthPickerDialog.kt:67`、6 处 feature `AlertDialog`、`feature/imports/IdentityEditorSheet.kt:69`
- **复现条件**：系统深色模式，打开任意确认框 / 月份选择器 / 成员详情 / 身份编辑 BottomSheet。
- **现象**：规范 §11 明确「页面底 `#0C0E11` → 卡片 `#171A1F` → 浮层 `#1B1F25`，每一档至少 1.05:1 面差，**且必须同时有 1px 描边**」。`Color.kt:268` 已经把 `surfaceContainerHigh = DarkPalette.surfaceElevated(#1B1F25)` 映射好，M3 `AlertDialog` 默认 `containerColor` 正是 `surfaceContainerHigh`。但 9 处代码**显式覆盖成 `MaterialTheme.colorScheme.surface`**（深色 `#171A1F`，与白卡同档），浮层层级被压回卡片层级；且这些 `AlertDialog` 全都没有 `BorderStroke`，深色 OLED 上边界只剩一条极弱的面差。唯一没覆盖的 `StatsMemberBreakdownDialog.kt:44` 反而是正确的（其注释 `:33` 也这么写）——**同一个 App 内两套浮层底色**。`ModalBottomSheet` 更差：默认 `BottomSheetDefaults.ContainerColor` ≈ `surfaceContainerLow`（`Color.kt:266` = `#12151A`），比卡片还低一档，且 `tonalElevation = 0`。
- **建议修法**：所有 `AlertDialog` 统一 `containerColor = LocalCocWarColors.current.surfaceElevated`（或 `MaterialTheme.colorScheme.surfaceContainerHigh`），删除 `= surface` 的覆盖；`ModalBottomSheet` 显式传 `containerColor = LocalCocWarColors.current.surfaceElevated` + `shape = LocalCocWarShapes.current.bottomSheet`（28dp）。1px 描边用 `Surface(color = ..., border = BorderStroke(LocalCocWarSizes.current.borderWidth, LocalCocWarColors.current.border))` 包住 Dialog 内容根（M3 `AlertDialog` 无 border 参数，需在 `text`/自定义内容外层加）。统一后 `StatsMemberBreakdownDialog` 不用改。
- **证据**：
  ```
  $ grep -rn "containerColor = .*surface" --include="*.kt" core/ui/components/ feature/
  ConfirmDialog.kt:52        containerColor = scheme.surface,
  MonthPickerDialog.kt:67    containerColor = MaterialTheme.colorScheme.surface,
  RosterDialogs.kt:49,157,236 / IdentityDialogs.kt:100 / IdentityDangerDialogs.kt:51,167  同上
  Color.kt:78    DarkPalette.surfaceElevated = Color(0xFF1B1F25)
  Color.kt:266   surfaceContainerLow  = Color(0xFF12151A)
  Color.kt:268   surfaceContainerHigh = DarkPalette.surfaceElevated
  StatsMemberBreakdownDialog.kt:44  AlertDialog(                       // 无 containerColor → 正确
  IdentityEditorSheet.kt:69         ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) { ... }  // 无 containerColor
  UI-DESIGN-SPEC.md:906-910   「浮层 #1B1F25」「必须同时有 1px 描边」
  ```

### LA-08 · P1 ·【确定】· `feature/stats/StatsMetricCell.kt:49-64`、`feature/eventdetail/EventDetailStatsCard.kt:133-149`、`feature/backup/BackupConflictCard.kt:55-81`
- **复现条件**：系统字号 200%，统计「总览/成员数据」或详情单场统计、备份导入冲突列表。
- **现象**：`StatsMetricCell` 的 value 是 `CocWarNumericStyles.label`（14sp→28sp）+ `maxLines = 1, softWrap = false`（**没有 `overflow`**），label 也是 `maxLines = 1 + Ellipsis`；在 `StatsOverviewView.kt:205-219` / `StatsMembersView.kt:209-227` 里 3 个格子共享 `weight(1f)`，320dp 下每格 ≈ 93dp。200% 字号下 `"100.0%"` 约 100dp → **数字被直接裁掉尾部且无省略号**（比截断更隐蔽）；标签 `"使用进攻"` ≈ 96dp → 变成「使用进…」，格子语义消失。`EventDetailStatsCard.StatPair` 里 `widthIn(min = 56.dp)` 的数值列会随字号长到 ~102dp，把 `weight(1f)` 的口径标签挤到近乎 0dp。`BackupConflictCard` 三行关键比对信息（战报名 / 「本机: …」/「备份: …」）全是 `maxLines = 1 + Ellipsis`，放大后用户**看不到要采用哪一份**。这些正是 Robolectric 断言「有文本节点」测不出来的。
- **建议修法**：数值列改 `softWrap = false` + `overflow = TextOverflow.Ellipsis`（至少可见截断），并给 `StatsMetricCell` 的 `Column` 加 `Modifier.widthIn(min = ...)` 后让外层 `Row` 在 `fontScale > 1.3` 时改为 `verticalArrangement` 纵向堆叠（用 `LocalDensity.current.fontScale` 分支）；或者更省事：`CocWarNumericStyles` 增加一套 `labelCompact`，`fontScale > 1.3` 时给数字样式乘 `0.8f` 的 `fontSize`（在 Token 层做，不违反 §15.14）。`BackupConflictCard` 的三行改 `maxLines = 2` + `overflow = Ellipsis`，并给「本机/备份」前缀单独一个 `Text` 不被截断。
- **证据**：
  ```
  StatsMetricCell.kt:53  maxLines = 1, overflow = TextOverflow.Ellipsis   // label
  StatsMetricCell.kt:61  maxLines = 1, softWrap = false                   // value，无 overflow
  StatsOverviewView.kt:205-219  StatsMetricCell(... modifier = Modifier.weight(1f)) ×3
  EventDetailStatsCard.kt:146  maxLines = 1, softWrap = false
  EventDetailStatsCard.kt:148  modifier = Modifier.widthIn(min = STAT_VALUE_MIN_WIDTH)  // 56.dp，会随字号撑长
  BackupConflictCard.kt:59,69,79  三处 maxLines = 1 / overflow = Ellipsis
  ```

---

## 2. P2 · 打磨（10 条）

### LA-09 · P2 ·【确定】· `app/WarToolApp.kt:129` + 4 个一级 tab 页 Scaffold
- **复现条件**：任意带手势导航条的设备，进入首页/战报/成员/更多（有 `AppBottomBar` 的路由）。
- **现象**：外层 Scaffold 的 `innerPadding.calculateBottomPadding()` = `AppBottomBar` 的**实测全高**（`72dp + 1dp 分隔线 + navigationBarsPadding()` ≈ 24dp ≈ 97dp），`NavHost` 被 `padding(bottom = 97dp)`。内层页面 Scaffold 用默认 `contentWindowInsets = systemBars ∪ cutout`，无 `bottomBar` → `contentPadding.bottom` 又加上 `navigationBars` ≈ 24dp。`AppBottomBar` 的 `navigationBarsPadding()` 是 **NavHost 的兄弟节点**，其消费不会传进 NavHost 子树，所以这 24dp 是**重复叠加**，页面底部出现一段空白死区；`LazyColumn` 再叠 `contentPadding(bottom = spacing.x7 = 32dp)`，最后一行离底栏过远。
- **建议修法**：在 `WarToolApp.kt:129` 的 `NavHost` modifier 追加 `.consumeWindowInsets(WindowInsets.navigationBars)`（仅在 `selectedTab != null` 时），让内层 Scaffold 的 `onConsumedWindowInsetsChanged` 自动 exclude；或给 4 个一级页 Scaffold 传 `contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.navigationBars)`。**不要**给页面直接加 `navigationBarsPadding()`（会造成第三份）。
- **证据**：
  ```
  WarToolApp.kt:110  contentWindowInsets = WindowInsets(0, 0, 0, 0),
  WarToolApp.kt:129  NavHost(modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()))
  AppBottomBar.kt:98  .navigationBarsPadding()      // 与 NavHost 是兄弟
  $ grep -rn "statusBarsPadding\|systemBarsPadding\|safeDrawingPadding" app/src/main/java/  → (none)
  Scaffold.kt (AOSP): bottom = bottomBarHeight?.toDp() ?: insets.calculateBottomPadding()
  ```

### LA-10 · P2 ·【确定】· `feature/roster/RosterList.kt:231-243`
- **复现条件**：花名册任意成员行，点「职位」小标签。
- **现象**：`RoleChip` 的 `Box` 包着 `StatusChip`，而 `StatusChip.kt:67` 只有 `.heightIn(min = sizes.chipHeight = 26.dp)` + `padding(vertical = 4dp)` → 实际热区约 **34dp 高**，远低于 §10.1 / spec 10.1 的 48dp。更糟的是它嵌在 `RosterRow.kt:199` 整行 `.clickable(onClick = onOpenDetail)` 内部，两个可点节点垂直方向几乎贴在一起（行内 `spacedBy(spacing.x1 = 4dp)` < §10.1 要求的相邻留白 8dp），容易「想改职位却进了详情」。
- **建议修法**：`RoleChip` 的 `Box` 加 `.heightIn(min = LocalCocWarSizes.current.minTouchTarget)` + `.padding(vertical = spacing.x2)`，让可点区域 ≥48dp；或在 `StatusChip` 增加 `clickable: (() -> Unit)? = null` 参数并在内部用 `Modifier.sizeIn(minHeight = sizes.minTouchTarget).clickable(...)`, 统一收口（同时解决 `EventListItems.kt:348` 的 `EventListTypeBadge` 只读 chip 不受影响）。
- **证据**：`RosterList.kt:238 .semantics{...} / :240 .clickable(role = SemanticsRole.Button, onClick = onClick)`；`StatusChip.kt:67 .heightIn(min = sizes.chipHeight)`（`Dimens.kt:54 chipHeight = 26.dp`）；`RosterList.kt:199 .clickable(onClick = onOpenDetail)`。

### LA-11 · P2 ·【确定】· `feature/stats/StatsFilterBar.kt:118,152` / `feature/eventlist/EventListFilterBar.kt:82,115`
- **复现条件**：任意机型，统计/战报列表筛选胶囊。
- **现象**：M3 `FilterChip` / `AssistChip` 默认高度 **32dp**，两处都没像 `ImportInputPane.kt:160,166` 那样补 `Modifier.heightIn(min = minTouchTarget)`；只有 `SingleChoiceSegmentedButtonRow`（`StatsFilterBar.kt:89`）达标。§10.1 要求 48dp。
- **建议修法**：四个 chip 统一补 `.heightIn(min = LocalCocWarSizes.current.minTouchTarget)`（照抄 `ImportInputPane.kt:160` 写法）。
- **证据**：`$ grep -n "heightIn\|FilterChip(\|AssistChip(" feature/stats/StatsFilterBar.kt feature/eventlist/EventListFilterBar.kt feature/imports/ImportInputPane.kt` → 只有 `StatsFilterBar.kt:89` 与 `ImportInputPane.kt:160,166` 有 `heightIn`。

### LA-12 · P2 ·【确定】· `feature/imports/ImportPreviewPane.kt:69,75,84,92,99,110,114` / `feature/backup/BackupImportPreviewPane.kt:59,61,64,67,75` / `feature/imports/ImportSourceImages.kt:72`
- **复现条件**：导入预览切换「看不清/联赛已满」提示开关、或备份预览新增读取警告后列表项数变化；或原图缩略图列表增删。
- **现象**：12 处 `item { ... }` **无 `key`**，`LazyColumn` 靠位置索引定位；条件项出现/消失会让后续所有 item 的 slot 复用错位，滚动位置与 `SourceImageViewer` 的 `viewerIndex` 状态错乱。`ImportSourceImages.kt:72` 用 `key = { index, _ -> index }` 是**索引 key，等同不稳定**。违反 spec §14.3「使用稳定的 LazyColumn key」。
- **建议修法**：`item(key = "type") / "unclear" / "league-full" / "rows" / "source-images" / "warnings" / "save-failure"` 等语义常量；备份侧同理。缩略图 `key = { _, uri -> uri.toString() }`。
- **证据**：对照 `grep -rn "item(key = \|itemsIndexed(" feature/` → `StatsOverviewView.kt:66,67`、`StatsMembersView.kt:68,69`、`EventDetailScreen.kt:241-272`、`EventListItems.kt:78,87`、`ScreenshotGalleryScreen.kt:159`、`GuideScreen.kt:101` 都带 key，只有导入/备份预览这一组漏了。

### LA-13 · P2 ·【确定】· `feature/eventdetail/EventDetailMemberTable.kt:93-125, 155-213`
- **复现条件**：320dp 宽，详情页成员表，某成员 `linkStatus == PENDING`。
- **现象**：不溢出但**严重挤压**。可用宽 = 320 − 2×16(页面) − 2×16(`SectionCard` 内边距) = 256dp；首行固定开销 = `RANK_COLUMN_MIN_WIDTH(28)` + 3×`spacedBy(8)` + `Spacer(width = starSizeCompact × 6 = 72dp)`（:116，列头占位）+ `STARS_VALUE_MIN_WIDTH(24)` = **148dp**，姓名 `Column(weight(1f))` 只剩 **108dp**。姓名内还有 `PendingMark()` 的 `StatusChip("待确认")`（:188 / `strings_eventdetail.xml:39`），约 56dp → 玩家名实际只有 ~44dp，`bodyLarge` 下约 2～3 个字。200% 字号时更极端。`StarRating` 的 72dp 是 `Canvas(Modifier.size(width = starSize * maxStars, height = starSize))`，**不随 fontScale 变大**（这是对的），但 6 星 + 序号 + 数字在 256dp 里占了近 6 成。
- **建议修法**：`fontScale > 1.3 || screenWidthDp < 360` 时把 `StarRating` 从 6 颗图形降为「`★ n/6`」文字（保留 `:128` 的「有效贡献」脚注），释放 72dp；或把 `Spacer` 与 `StarRating` 改 `Modifier.widthIn(max = ...)` 并允许星数换行到第二行。`AttackSlotCell`（:282 `heightIn(min = 56dp)`）在 200% 下 `"100%"` + `"↑50"` 两行 `softWrap = false` 无 ellipsis，也会被裁。
- **证据**：`EventDetailMemberTable.kt:116 Spacer(modifier = Modifier.width(sizes.starSizeCompact * TOTAL_STARS_MAX))`；`:350-356 TOTAL_STARS_MAX = 6 / RANK_COLUMN_MIN_WIDTH = 28.dp / STARS_VALUE_MIN_WIDTH = 24.dp`；`Dimens.kt:50 starSizeCompact = 12.dp`。

### LA-14 · P2 ·【确定】· `feature/stats/StatsRateRing.kt:42-52, 78-89`
- **复现条件**：系统字号 200%，统计总览 Hero 卡。
- **现象**：`ringDiameter = sizes.buttonHeight * 2 = 96dp` 用 `.size(ringDiameter)` **写死**；内部 `Column` 是 `CocWarNumericStyles.title`（18sp→36sp，行高 26sp→52dp）+ `bodySmall`（12sp→24sp，行高 18sp→36dp）+ `spacedBy(4dp)` = **92dp**，几乎顶满 96dp，且环的 `strokeWidth = spacing.x2 = 8dp` 会盖住文字外缘。同时 `StatsOverviewView.kt:90` 的 `Row` 用 `Arrangement.SpaceBetween` + `StatItem.weight(1f)`，320dp 下 StatItem 只剩 160dp 放 `CocWarNumericStyles.headline`（26sp→52sp）的数字 + 单位。
- **建议修法**：`.size(ringDiameter)` → `.sizeIn(min = ringDiameter, max = ringDiameter * 1.5f)` 并按 `LocalDensity.current.fontScale` 缩放直径；或把环内文字在 `fontScale > 1.3` 时收成一行（`Column` 改 `Row`），`label` 移到环外 `caption`。
- **证据**：`StatsRateRing.kt:51 .size(ringDiameter)`；`:79-88` 两个 `Text` 无 `maxLines`；`Dimens.kt:31 buttonHeight = 48.dp`。

### LA-15 · P2 ·【确定】· `feature/roster/RosterList.kt:64-65, 83, 341`
- **复现条件**：花名册满 50 人（PRD FR-6.2 上限），快速滚动 / 筛选输入重排。
- **现象**：`RosterGroupedList` 是 `Column + verticalScroll`，内部 `RosterList.kt:83 members.forEachIndexed` **全量组合 50 个 `SwipeToRemoveRow`**，每个都 `rememberSwipeToDismissBoxState`（内部 `rememberSaveable`）→ 50 份状态 + 50 个 `anchoredDraggable` 节点一次性入组合；筛选字符每敲一次 `state.visible` 变化，整块 `SectionCard` 重组，50 行全部重新参与测量。23:05 加的 `swipingMemberId` 锁解决了「多行同时滑开」，但没解决**重组成本与状态保留**（`remember(row.member.id)` 在无 LazyColumn key 的情况下，行被移出可视区后状态仍常驻）。注释 `:64-65` 称「50 行全量组合成本可接受」，属合理取舍，但需留档。
- **建议修法**：保持白卡整体圆角的前提下，把 `RosterGroupedList` 自身改成 `LazyColumn`：`item(key = "header") { SectionHeader }` + `itemsIndexed(members, key = { _, r -> r.member.id }) { ... }`，首/末行 `Modifier.clip` 出上下圆角、中间行用 `SectionDivider`；这样 `SwipeToDismissBox` 的 `key` 与 LazyColumn 的 key 对齐，滚动出屏的行状态由 LazyColumn 管理。若坚持 `Column`，至少给 `forEachIndexed` 每行包 `key(row.member.id) { ... }`（`androidx.compose.runtime.key`）让重组可跳过。
- **证据**：`RosterList.kt:83 members.forEachIndexed`（无 `key()`）；`:341 .verticalScroll(rememberScrollState())`；`:120 remember(row.member.id)`；`RosterScreen.kt:231` 传入 `state.visible`。

### LA-16 · P2 ·【确定】· `feature/eventdetail/EventDetailHeader.kt:121-143`
- **复现条件**：系统字号 200%，详情页头部卡（或 320dp + 长摧毁率字符串）。
- **现象**：`HeaderMetric` 的 `value` 用 `CocWarNumericStyles.headline`（26sp→52sp，`emphasis`）或 `title`（18sp→36sp），却写 `maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis`（:125-127）。三个 `Modifier.weight(1f)`（:84,90,96）在 320dp 下各约 77dp；`event.clanTotalDestruction` 是字符串（如 `"87.5%"`），200% 下约 110dp → **关键数字「总摧毁率」变成 `87.…`**。§15.10「为了视觉效果牺牲数字可读性一律不通过」。
- **建议修法**：数值 `Text` 去掉 `overflow = Ellipsis`，改 `Modifier.weight(1f)` 内 `wrapContentWidth` + `fontScale > 1.3` 时三列改两行（`Column` 分组）；或复用 `EventDetailStatsCard.kt:148` 的 `widthIn(min = …)` 思路，让列可随字号增长并把 `label`/`caption` 换行。
- **证据**：`EventDetailHeader.kt:125-127`；`:84,90,96 Modifier.weight(1f)`；`:87 value = event.clanTotalDestruction`（String，非纯整数）。

### LA-17 · P2 ·【确定】· `feature/backup/BackupConflictCard.kt:55-81`
- **复现条件**：备份导入预览存在冲突场次，320dp 或 200% 字号。
- **现象**：与 LA-08 同源但独立于此：三行 `Text` 全是 `maxLines = 1 + Ellipsis`，分别是战报名、`「本机：…」`、`「备份：…」`。`backupEventSummaryText` 会拼入时间/规模，放大后三行都只剩前缀，用户**无法判断该勾选「采用备份」还是「保留本机」**——这是 FR-8.2 的核心决策信息。
- **建议修法**：三行改 `maxLines = 2`（前缀单独 `Text` + 内容 `Text` 的 `Row`），`overflow = Ellipsis` 保留；`adoptLabel` 与 `Switch`（:83-90 区域）保持 ≥48dp 热区。
- **证据**：`BackupConflictCard.kt:59,69,79` 三处 `maxLines = 1 / overflow = TextOverflow.Ellipsis`；`BackupImportPreviewPane.kt:199-208` 冲突列表。

### LA-18 · P2 ·【确定】· `core/ui/components/MonthPickerDialog.kt:112-127, 164-175`
- **复现条件**：系统字号 200%，从战报列表/统计页打开月份选择器（尤其横屏或矮屏）。
- **现象**：`(1..12).chunked(4)` 生成 3 行 `Row`，4 个 `MonthCell` 各 `Modifier.weight(1f)` + `spacedBy(8dp)`；Dialog 在 320dp 屏上内容宽约 224dp，每格 ≈ 50dp，`monthLabel`「11月」在 200% 下 `bodyMedium` 14sp→28sp 约 60dp → `Text` 无 `maxLines` 会**换行**，把 `heightIn(min = 48dp)` 撑到 ~90dp，3 行 270dp；加上年份行 48dp、标题、按钮与间距，整个 `text` 槽 `Column` 无 `verticalScroll` → 矮屏/横屏下按钮被挤出对话框。
- **建议修法**：给 `MonthCell` 的 `Text` 补 `maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis`；`text = { Column(Modifier.verticalScroll(rememberScrollState())) { ... } }`；或 `fontScale > 1.3` 时网格由 4 列改 3 列（`chunked(3)`）。
- **证据**：`MonthPickerDialog.kt:112 (1..12).chunked(4)`；`:164-175 MonthCell` 的 `Text` 无 `maxLines`；`:76 Column(verticalArrangement = spacedBy(spacing.x3))` 无 `verticalScroll`。

---

## 3. P3 · 需真机才能确认的怀疑项（5 条，不判缺陷）

| ID | 文件:行号 | 复现条件 | 现象（怀疑） | 建议修法 | 证据 |
| --- | --- | --- | --- | --- | --- |
| LA-19 · P3 ·【怀疑】 | `feature/roster/RosterScreen.kt:162` + `app/WarToolApp.kt:111-124` | 320dp 矮屏 + 200% 字号，聚焦花名册筛选框 | `imePadding()` 让内层 Scaffold 收缩，但 `AppBottomBar` 不随键盘隐藏（仍占 ~97dp），叠加状态栏 + `AppTopBar` + IME 后可用内容高度可能不足一屏；键盘/底栏/输入框三者是否互相挤压需真机量 | 若实测不足，`selectedTab != null` 时在 IME 可见（`WindowInsets.isImeVisible`）时隐藏 `AppBottomBar`，或把 `RosterFilterBar` 提到 `topBar` 下方固定并给列表 `imePadding()` | `RosterScreen.kt:162 .imePadding()`；`WarToolApp.kt:112 if (selectedTab != null) AppBottomBar(...)` |
| LA-20 · P3 ·【怀疑】 | `core/ui/components/StatusChip.kt:70` + `feature/eventdetail/EventDetailMemberTable.kt:233-235` | TalkBack 打开，详情页 PENDING 成员 | `StatusChip` 自身 `semantics(mergeDescendants = true) {}`，外层 `PendingMark` 又套一层 `Column.semantics(mergeDescendants = true) { contentDescription = ... }` → 嵌套合并可能产生两个语义节点或覆盖，读屏重复/漏读 | 去掉 `PendingMark` 外层的 `Column`，直接 `StatusChip(... modifier = Modifier.semantics { contentDescription = description })`；用语义树 dump 复核 | `StatusChip.kt:70`；`EventDetailMemberTable.kt:235` |
| LA-21 · P3 ·【怀疑】 | `feature/roster/RosterDialogs.kt:259-287` | 320dp + 200% 字号，打开成员详情弹层 | `confirmButton` 的 `Row` 里「移出花名册」+「关闭」两个 `TextButton` 并排，200% 下总宽可能超过 AlertDialog 内容宽；M3 的 `AlertDialogFlowRow` 是否换行需实测 | 给「移出花名册」加 `Modifier.weight(1f, fill = false)` + `maxLines = 1`，或改 `dismissButton` 槽让 M3 自己排布 | `RosterDialogs.kt:261 Row(horizontalArrangement = spacedBy(spacing.x2))`；`strings_roster.xml:26 移出花名册` |
| LA-22 · P3 ·【怀疑】 | `core/ui/components/AppBottomBar.kt:85-98` | 横屏 / 打孔屏，`displayCutout` 在左右侧 | 底栏 `fillMaxWidth()` + 只做 `navigationBarsPadding()`，没有 `displayCutoutPadding()` / `safeDrawing` 的水平分量；5 个 tab（尤其最左「首页」、最右「更多」）可能被刘海裁到 | 给 `Column` 的 modifier 追加 `.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))`；或直接用 `safeDrawingPadding()` 替换 `navigationBarsPadding()` | `AppBottomBar.kt:98 .navigationBarsPadding()`（全项目唯一的 inset padding） |
| LA-23 · P3 ·【怀疑】 | `feature/home/HomeScreen.kt:149-155` | 200% 字号，首页 | 品牌标题 `headlineMedium`（22sp→44sp）写 `maxLines = 1` 但**没有 `overflow`/`softWrap`**，长文案可能静默裁切且无省略号；副标题 `maxLines = 2` 同样无 overflow | 补 `overflow = TextOverflow.Ellipsis`，或 `maxLines = 2` 允许换行 | `HomeScreen.kt:153 maxLines = 1, / :154 .semantics { heading() }`（无 overflow） |

> **P3 判定口径**：以上 5 条依赖具体 ROM 的 IME 高度、TalkBack 语义合并行为、M3 FlowRow 版本差异或横屏 cutout 数值，静态 grep 无法定论；**请勿据此改代码**，先用 `adb shell settings put system font_scale 2.0` + `wm size 640x1280` + `cmd uimode night yes` 复现实测。

---

## 4. 「确定问题」与「怀疑项」对照

- **确定问题（18 条）**：LA-01～LA-18。判定依据为 (a) 有明确代码行 + 可推导的布局约束（如 `.height(26.dp)`、`contentPadding.bottom = 72dp`、`344dp > 288dp`），或 (b) 与 `UI-DESIGN-SPEC` §11/§10.1/§14.3 条款直接冲突且有 grep 清单。这些**不需要真机即可定论**，开发可直接按「建议修法」定位。
- **需真机确认的怀疑项（5 条）**：LA-19～LA-23，见 §3 表。
- **本报告刻意不计入**：字体 200% 月份胶囊 / 底栏 / 按钮文字（23:27 已修）、全项目 0 处 `imePadding()`（已加 4 处）、星数「有效贡献」脚注（已补）、`RosterList` 多行同时滑开（已加单行锁）、使用说明页彩色徽标 / 战报列表自绘空态 / 可逆操作误用 `ConfirmDialog`（属于 [05-visual-audit.md](05-visual-audit.md) 范围，不重复）。

---

## 5. 已做对、不要改（12 条）

1. **feature 层硬编码颜色 = 0**。`grep -rn "Color(0x\|Color\." feature/` 仅命中 `CloudWarCropHeuristic.kt:117-119` 的 `Color.red/green/blue(color)` —— 这是 `android.graphics.Color` 的**通道提取函数**（算亮度做裁剪），不是 UI 色值；十六进制色值全部集中在 `core/ui/theme/Color.kt`。
2. **键盘 insets 的落点正确且不重复**：`CloudOcrSettingsScreen.kt:108`、`RosterScreen.kt:162`、`IdentityScreen.kt:121`、`ImportContent.kt:90` 四处 `imePadding()` **每页只加一处**，且都加在页面级 Scaffold / 内容根，没有往子组件叠加（双份 `imePadding` 会互相 `consume` 出 0 或翻倍）。`CloudProfileEditorPage` 挂在 CloudOcrSettingsScreen 内，已被覆盖。
3. **`WarToolApp` 零 `contentWindowInsets` 的分层做法是对的**：`WarToolApp.kt:110` 显式 `WindowInsets(0,0,0,0)` + 各页面自带 Scaffold，配合 `AppBottomBar.kt:98` 的 `navigationBarsPadding()`，避免了「外层 Scaffold 加 top inset、内层 TopAppBar 又加一次」的经典双份状态栏。全项目 `grep "statusBarsPadding|systemBarsPadding"` = **0 命中**，没有重复叠加。（LA-09 只是 nav inset 的一处余量，不动骨架。）
4. **左滑删除的两个可见替代入口齐全**：详情页顶栏 `EventDetailScreen.kt:178` 的红色 `IconButton`、成员详情弹层 `RosterDialogs.kt:267` 的红色 `TextButton(onRequestRemove)`，符合 spec §10.3.1 与 §15.13「手势不能是唯一入口」。删掉任一入口即违规。
5. **导入 / 备份预览的操作条不是浮层**：`ImportPreviewPane.kt:58-123`、`BackupImportPreviewPane.kt:48-88` 用 `Column { LazyColumn(Modifier.weight(1f)); PreviewActionBar() }`，主操作是**兄弟节点**，`contentPadding(bottom = spacing.x3)` 不会与固定区冲突，最后一行不会被遮。这正是 LA-03 应该照抄的形态。
6. **图片 / 截图页面保留原色**：`ImportSourceImages.kt:195-203`、`ScreenshotGalleryViewer.kt:71-76` 的 `Image(bitmap = …)` 均无 `colorFilter` / `tint` / `ColorMatrix`，`ContentScale.Fit` 只做等比缩放；`Surface(surfaceVariant)` 只是留白底，不污染原图，符合 §11 末条。
7. **绝大多数 `LazyColumn` 有稳定 key**：`EventListItems.kt:87`（`event.id`）、`IdentityMemberTab.kt:73`（`member.id`）、`IdentityPendingTab.kt:59`、`IdentitySuggestionTab.kt:46`、`IdentityOperationTab.kt:45`、`ScreenshotGalleryScreen.kt:159`（`fileName`）、`GuideScreen.kt:101`、`SeasonScreen.kt:162-178`、`StatsOverviewView.kt:66-67`、`StatsMembersView.kt:68-69`、`StatsAlertsView.kt:53,59`、`EventDetailScreen.kt:241-272`、`CloudProfileEditorPage.kt:67-109`、`CloudSettingsOverview.kt:44,47` —— 全部语义 key。只有 LA-12 列的导入/备份预览漏了。
8. **数字排版三件套**：`CocWarNumericStyles`（`Type.kt:103-129` 的 `tnum`）+ `TextAlign.End` + `widthIn(min = …)`（而非死宽度），见 `EventDetailStatsCard.kt:148`、`EventDetailMemberTable.kt:106,123,170,211`、`StatsOverviewView.kt:183`。字号放大时列可增长、右对齐锚点不变，是正确做法（LA-08/LA-16 的问题是**没有配套省略/换行**，不是列宽策略本身）。
9. **行高统一 `heightIn(min = …)`**：`rowSingleLine = 56dp` / `rowTwoLine = 72dp` / `minTouchTarget = 48dp`（`Dimens.kt:29-40`），全项目除 LA-04 的两处步骤条外无硬 `height(dp)`；`PrimaryButton.kt:53` / `SecondaryButton.kt:42` 也是 `heightIn`，200% 字号下按钮可自然撑高（LA-03 正是利用了这一点才暴露出的高度差）。
10. **滚动容器 padding 顺序正确**：`HomeScreen.kt:109-113`、`SettingsScreen.kt:119-123` 都是 `.padding(contentPadding).verticalScroll(...).padding(内容)`，`GuideScreen.kt:93-98`、`EventDetailScreen.kt:230-238` 把 `contentPadding` 放外层、`LazyColumn.contentPadding` 放内层，符合 M3「verticalScroll 时 padding 加在滚动内容的子节点」要求。
11. **深色下固定操作条有边界**：`CloudEditorActionBar`（`CloudProfileEditorPage.kt:260`）、`ImportPreviewPane.kt:206`、`BackupImportPreviewPane.kt:226` 都用 `Surface(color = surface)` + `SectionDivider()`（`outlineVariant`，深色 `Color.kt:88 = #2A2F37`）画出 1px 上边线，不靠阴影表达层级，符合 §11「不要 tonal + shadow 双份」。
12. **`clearAndSetSemantics` 没有用在可点击节点上**：全部 6 处（`StatItem.kt:64`、`StarRating.kt:60`、`StatsMetricCell.kt:45`、`EventDetailStatsCard.kt:129`、`SeasonMembers.kt:126`、`LoadingState.kt:40`）的宿主都是纯展示 `Column`/`Row`/`Canvas`；可点击节点的语义（`RoleChip`、`EventListLeagueHeader`、`AttackSlotCell`）都用 `semantics {}` 合并，`Role.Button` / `onClick` 信息**没有被吞掉**。仅 LA-20 的嵌套合并需读屏复核。

---

## 6. 复核命令（供开发自检，均为只读）

```bash
# insets 全景
grep -rn "imePadding\|navigationBarsPadding\|contentWindowInsets\|WindowInsets\|statusBarsPadding\|systemBarsPadding" \
  app/src/main/java/com/cocwar/next/ --include="*.kt" | sort

# 硬编码颜色（feature 层应为 0 个 UI 色值）
grep -rn "Color(0x\|Color\." app/src/main/java/com/cocwar/next/feature/ --include="*.kt"

# 固定 height（应只剩 AppBottomBar 的 fontScale 缩放项）
grep -rn "\.height(sizes\.\|\.height(LocalCocWarSizes\|\.height(spacing\." \
  app/src/main/java/com/cocwar/next/ --include="*.kt"

# LazyColumn 无 key 的 item
grep -rn "^\s*item {\|key = { index" app/src/main/java/com/cocwar/next/feature/ --include="*.kt"

# 浮层底色与浮层组件
grep -rn "containerColor = .*surface\|ModalBottomSheet(" \
  app/src/main/java/com/cocwar/next/ --include="*.kt"

# 左滑复位时序
grep -rn "LaunchedEffect(pendingConfirm)\|dismissState.reset\|pendingConfirm = false" \
  app/src/main/java/com/cocwar/next/feature/ --include="*.kt"
```

**真机复核矩阵**（沿用 `06-ui-audit-2026-11.md` 的设备链路，不在本报告中执行）：
`wm size 640x1280`（320dp）× `settings put system font_scale 2.0` × `cmd uimode night yes|no`，逐页走一遍 LA-01～LA-08；LA-19～LA-23 单独在横屏 / TalkBack / 键盘弹出态确认。

---

> **只读声明**：本次审查除创建本文件外未执行任何 `write` / `edit` / `git checkout` / gradle 操作；未读取或参照 `../coc-tool/` 及任何历史实现。所有行号以 2026-11-06 23:36 CST 的工作区快照为准；若之后代码再次变更，请按 §6 的 grep 重新校准行号。
