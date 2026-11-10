# Material 3 / M3 Expressive 与 Android 平台规范研究

> 核实时间：2026-11-06。数据来源分三类，正文逐条标注：
> **[M3]** m3.material.io 官方规范页（页面为客户端渲染，正文不可直接抓取，故规格数值一律以 Compose token 源码为准，两边不一致时显式标注）
> **[TOKEN]** `androidx.compose.material3` 生成式 token 源码（`tokens/`，文件头 `// VERSION: 14_1_0`、`v0_210` 等）
> **[DAC]** developer.android.com 官方文档正文
> 无法确证的内容显式标「待核实」，不猜 URL。

---

## 0. 版本与当前状态（先把事实钉死）

| 项 | 值 | 出处 |
| --- | --- | --- |
| Compose Material3 **stable** | **1.4.0**，2025-09-24 发布 | [DAC](https://developer.android.com/jetpack/androidx/releases/compose-material3) |
| Compose Material3 **RC** | 1.5.0-rc01，2026-11-04（页面 Last Update = 2026-11-04） | 同上 |
| 本项目现状 | `composeBom = "2025.06.01"` → material3 **1.3.2**（1.3.2 发布于 2025-04-09） | `gradle/libs.versions.toml` + [DAC](https://developer.android.com/jetpack/androidx/releases/compose-material3) |
| BOM 最新 | 2026.09.00（映射表页面可选到 2026.09.00） | [DAC](https://developer.android.com/develop/ui/compose/bom/bom-mapping) |

### 0.1 M3 Expressive 到底 stable 了没有

- **M3 Expressive 是 2025 年 I/O 发布的 Material 3 视觉更新**，官方落地页：[m3.material.io/blog/building-with-m3-expressive](https://m3.material.io/blog/building-with-m3-expressive)。
- **分水岭在 1.4.0-beta01（2025-07-30）**：发布说明原文「All public APIs tagged with `ExperimentalMaterial3ExpressiveApi` or `ExperimentalMaterial3ComponentOverrideApi` have been **removed**, please switch to `1.5.0-alpha`」。即 **1.4.0 stable 不含任何 Expressive 组件**。
- Expressive 组件在 **1.5.0-alpha 系列逐步转正**：alpha17（2026-04-08）`TopAppBarScrollBehavior` 去实验化；alpha22 前后 `TopAppBar / MediumFlexibleTopAppBar / LargeFlexibleTopAppBar / TwoRowsTopAppBar / FlexibleBottomAppBar` 去实验化；同一区间 expressive `Button` / `FAB` / `Menu` / list item / `FloatingToolbar` 转为非实验。
- **结论（2026-11）**：M3 Expressive **视觉语言已被官方确立为 M3 的当前形态**，但在 **Jetpack Compose 侧仍是 RC（1.5.0-rc01）**，stable 通道只有 **1.4.0**。写代码时按此分层：能用的是 1.4.0 的 token/机制（`MotionScheme`、tonal surface、`TimePickerDialog`、新 SearchBar、`autoSize` Text），**不能用**的是一众 expressive 组件（`ButtonGroup`、`SplitButton`、expressive `TopAppBar` 变体、Carousel 稳定 API）。
- MDC-Android（Views）对 M3 Expressive 的支持版本：**待核实**（本次未取得 MDC 发布说明正文）。

### 0.2 已弃用 / 已改语义（升级会真实咬人的那些）

| 变更 | 内容 | 出处 |
| --- | --- | --- |
| M2 elevation overlay 体系 | MDC 原文：「Surface with elevation overlay has been replaced with tonal surface colors… The maintenance to the elevation overlay has been **discontinued**」。即 `Surface1–5` + primary overlay 的老办法作废，改用 `surfaceContainer*` 色阶 | [MDC Color.md](https://github.com/material-components/material-components-android/blob/master/docs/theming/Color.md) |
| `material-icons` 图标库 | 1.4.0 起「**no longer recommended**」，已从 material3 依赖链移除，推荐改用 **Material Symbols** 矢量 XML（fonts.google.com/icons 的 Android 页签） | [DAC 1.4.0 说明](https://developer.android.com/jetpack/androidx/releases/compose-material3) |
| 导航栏选中标签色 | 1.4.0 起 `NavigationBarItem` / `NavigationRailItem` 选中标签色由 `onSurface` 改为 **`secondary`** | 同上 |
| Chip 的 `horizontalSpacing` 参数 | 1.5.0-alpha16 移除（已废弃的 `FilterChip`/`AssistChip` 旧重载），改为 `horizontalArrangement` + `FilterChipDefaults.horizontalArrangement` | 同上 |
| Chip 形态 | **未选中 chip 圆角 = 12dp（`CornerMedium`），选中 = full（胶囊），按下 = 8dp（`CornerSmall`）**；不再统一 8dp | [TOKEN ChipsTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ChipsTokens.kt) |

---

## 1. Design tokens

### 1.1 Color roles：语义、配对与 tone

Compose `ColorScheme` 共 **48 个角色**（`primary`…`onTertiaryFixedVariant`，含 `surfaceTint`、`scrim`）。基线 tone 值（light/dark）来自 MDC 自动生成表：

| 角色族 | Light | Dark | 固定配对（content） | 语义 |
| --- | --- | --- | --- | --- |
| primary | primary40 | primary80 | onPrimary（white / primary20） | 主操作、选中 |
| primaryContainer | primary90 | primary30 | onPrimaryContainer（10 / 90） | 主色的低强调容器 |
| inversePrimary | primary80 | primary40 | — | 用于 inverseSurface 上的强调 |
| secondary | secondary40 | secondary80 | onSecondary | 次强调（不需抢主色时） |
| secondaryContainer | secondary90 | secondary30 | onSecondaryContainer | **导航栏选中指示器默认色** |
| tertiary | tertiary40 | tertiary80 | onTertiary | **对比强调**（不是「信息色」） |
| error | error40 | error80 | onError | 错误、破坏性 |
| surface | neutral98 | neutral6 | onSurface（10 / 90） | 页面底 |
| surfaceVariant | neutral_variant90 | neutral_variant30 | onSurfaceVariant（30 / 80） | 次级文字底 |
| surfaceContainerLowest | neutral100 | neutral4 | — | 卡片最浅层 |
| surfaceContainerLow | neutral96 | neutral10 | — | |
| surfaceContainer | neutral94 | neutral12 | — | **NavigationBar/BottomSheet 默认容器** |
| surfaceContainerHigh | neutral92 | neutral17 | — | 浮起层（对话框、菜单） |
| surfaceContainerHighest | neutral90 | neutral22 | — | 最高层 |
| surfaceDim / surfaceBright | neutral87 / neutral98 | neutral6 / neutral24 | — | 明暗两端参考 |
| outline | neutral_variant50 | neutral_variant60 | — | 强描边（输入框） |
| outlineVariant | neutral_variant80 | neutral_variant30 | — | 弱描边、分割线 |
| inverseSurface / inverseOnSurface | neutral20 / neutral95 | neutral90 / neutral20 | — | Snackbar 容器 |
| `*Fixed` / `*FixedDim` / `on*Fixed(Variant)`（12 个） | 90/80/10/30 恒定 | **同 light** | — | 不随明暗反转的品牌色 |
| scrim | black | black | — | 模态遮罩 |

出处：[MDC Color.md](https://github.com/material-components/material-components-android/blob/master/docs/theming/Color.md)、[M3 Color roles](https://m3.material.io/styles/color/roles)、角色数来自 [ColorScheme.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/ColorScheme.kt)。

**配对规则（三条硬约束）**：① 只有 `on*` 角色能放在对应容器上（`primaryContainer`↔`onPrimaryContainer`）；② `surface`/`surfaceContainer*` 上允许 `onSurface`、`onSurfaceVariant`、`primary`、`secondary`、`error`；③ 换自定义色时必须**保持同 tone 档**否则对比度会破（MDC 原文明示：主色 light 用 tone 40，自定义也从 40 起）。

### 1.2 surface tint / tonal elevation：M3 的「阴影」其实是颜色

- **不用 elevation overlay 了**（0.2 节）。层级靠 `surfaceContainerLowest → Low → (默认) → High → Highest` 五档容器色表达。
- Compose `Surface(tonalElevation = x)` 仍会做**颜色混色**：`surface` 与 `surfaceTint`（默认 = primary）按
  `alpha = ((4.5 × ln(elevation + 1)) + 2) / 100`
  叠加。换算成实际透明度：

  | elevation | 0dp | 1dp | 3dp | 6dp | 8dp | 12dp |
  | --- | --- | --- | --- | --- | --- | --- |
  | primary 混色 alpha | 2.0% | 5.1% | 8.2% | 10.8% | 11.9% | 13.5% |

  出处：[ColorScheme.kt `applyTonalElevation`](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/ColorScheme.kt)、[Surface.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Surface.kt)。
- **elevation 5 级（dp）**：Level0=0，Level1=1，Level2=3，Level3=6，Level4=8，Level5=12（[ElevationTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ElevationTokens.kt)）。
- **结论**：`tonalElevation`（改颜色）+ `shadowElevation`（画阴影）**同时用 = 双重强调**，是数据密集型界面最常见的「臃肿」来源。

### 1.3 state layer 数值（官方 token，非传闻）

| 交互态 | 叠加层不透明度（overlay alpha） | 出处 |
| --- | --- | --- |
| hover | **0.08** | `StateTokens.HoverStateLayerOpacity` |
| focus | **0.10** | `StateTokens.FocusStateLayerOpacity` |
| pressed | **0.10** | `StateTokens.PressedStateLayerOpacity` |
| dragged | **0.16** | `StateTokens.DraggedStateLayerOpacity` |
| disabled 内容（文字/图标） | **0.38** | `FilledButtonTokens.DisabledLabelTextOpacity` / `DisabledIconOpacity` |
| disabled 容器 | **0.10**（1.4 token） | `FilledButtonTokens.DisabledContainerOpacity` |

出处：[StateTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/StateTokens.kt)、[FilledButtonTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FilledButtonTokens.kt)。
**注意分歧**：M3 网页规范对 disabled 容器的表述通常是 12%，而当前 token 是 **0.10**（[M3 applying states](https://m3.material.io/foundations/interaction/states/applying-states) 正文不可抓取，此项标「**按 token 取值 0.10**，网页版 12% 待核实」）。工程上以 token 为准。

### 1.4 type scale 15 档（sp / 行高 / 字距 / 字重）

| 角色 | Size | LineHeight | Tracking | Weight |
| --- | --- | --- | --- | --- |
| Display Large | 57 | 64 | -0.2 | Regular(400) |
| Display Medium | 45 | 52 | 0 | Regular |
| Display Small | 36 | 44 | 0 | Regular |
| Headline Large | 32 | 40 | 0 | Regular |
| Headline Medium | 28 | 36 | 0 | Regular |
| Headline Small | 24 | 32 | 0 | Regular |
| Title Large | 22 | 28 | 0 | Regular |
| Title Medium | 16 | 24 | 0.2 | Medium(500) |
| Title Small | 14 | 20 | 0.1 | Medium |
| Body Large | 16 | 24 | 0.5 | Regular |
| Body Medium | 14 | 20 | 0.2 | Regular |
| Body Small | 12 | 16 | 0.4 | Regular |
| Label Large | 14 | 20 | 0.1 | Medium |
| Label Medium | 12 | 16 | 0.5 | Medium |
| Label Small | 11 | 16 | 0.5 | Medium |

出处：[TypeScaleTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/TypeScaleTokens.kt)（`VERSION: 14_1_0`）、[M3 type scale tokens](https://m3.material.io/styles/typography/type-scale-tokens)。
**Expressive 增量**：新增 15 个 `*Emphasized` 变体（如 `titleLargeEmphasized`），语义是「同一档 + 更高字重/更紧行高」，**不新增字号档**（[Typography.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Typography.kt)）。

### 1.5 shape scale（dp）

| token | 值 | 典型落点 |
| --- | --- | --- |
| none | 0 | 列表项容器（`ListItemTokens.ItemContainerShape`）、整宽分割 |
| extraSmall | 4 | 列表项 pressed/expressive 容器、菜单项 |
| small | 8 | 紧凑卡片、chip 按下态 |
| medium | 12 | **Card 默认**、chip 未选中 |
| large | 16 | FAB、大型卡片 |
| extraLarge | 28 | 侧边抽屉、**bottom sheet 顶部** |
| extraExtraLarge | 48 | 超大容器 |
| full | 50%/CircleShape | chip 选中、active indicator、头像 |

附加：`extraLargeIncreased = 32`、`largeIncreased = 20`（Expressive 新增档，用于大屏）。出处：[ShapeTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ShapeTokens.kt)、[M3 shape scale](https://m3.material.io/styles/shape/shape-scale-tokens)。

---

## 2. 布局

### 2.1 栅格与间距

- **8dp 栅格**用于块与块之间、组件外部留白；**4dp 子栅格**用于图标内边距、紧凑组件内部（[M3 spacing](https://m3.material.io/styles/spacing/overview)、[grids & spacing](https://m3.material.io/foundations/layout/grids-spacing/density)）。
- 间距阶梯（工程可用集合）：4 / 8 / 12 / 16 / 24 / 32 / 40 dp。
- 页面左右边距：手机 **16dp**；宽度 ≥600dp 20dp；≥840dp 24dp（与 M3 一致）。
- 列表项高度（[ListTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ListTokens.kt)）：**单行 56 / 双行 72 / 三行 88 dp**；列表整体容器在 expressive 下为 `CornerLarge`(16)，基线是 0。

### 2.2 window size class（含 pane 数）

| 宽度类 | 断点 | pane | 高度类 | 断点 |
| --- | --- | --- | --- | --- |
| Compact | < 600dp（99.96% 手机竖屏） | **1** | Compact | < 480dp（99.78% 手机横屏） |
| Medium | 600–840dp | **1**（可 2，如展开态折叠屏） | Medium | 480–900dp |
| Expanded | 840–1200dp | **2**（list-detail 生效） | Expanded | ≥ 900dp |
| Large | 1200–1600dp | 2–3 | — | — |
| Extra-large | ≥ 1600dp | 3 | — | — |

出处：[DAC window size classes](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes)（断点表原文）；pane 行为见 [list-detail](https://developer.android.com/develop/ui/compose/layouts/adaptive/list-detail)（「In large windows, the list and detail panes appear side by side；In small windows, only one pane is visible at a time」）与 [M3 canonical layouts](https://m3.material.io/foundations/layout/canonical-layouts)。
**重要**：size class 由**窗口**决定而非设备；分屏/折叠/旋转会实时变；**不要写成 `isTablet` 逻辑**（DAC 原文）。

---

## 3. 组件规范（数值 + 判据）

### 3.1 top app bar

| 变体 | 容器高度 | 标题样式 | 滚动行为 |
| --- | --- | --- | --- |
| small | **64dp** | titleLarge | 固定 / `enterAlways` 折叠 |
| medium | **112dp**（折叠后 64） | headlineSmall | 滚动收起为大标题→small |
| large | **152dp**（折叠后 64） | headlineMedium | 同上，收起幅度更大 |

出处：[AppBarSmallTokens](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/AppBarSmallTokens.kt) / [Medium](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/AppBarMediumTokens.kt) / [Large](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/AppBarLargeTokens.kt)、[M3 top app bar](https://m3.material.io/components/top-app-bar/overview)。
判据：**能一屏看清就不折叠**；折叠是为「顶部有品牌/大标题、内容必须让位」的场景，数据工具页（列表/表格）用 small + 固定最省心。

### 3.2 navigation bar

- 目标数 **3–5**（少于 3 用 tab/segmented，多于 5 用 drawer）。[M3 nav bar](https://m3.material.io/components/navigation-bar/overview)
- 容器高：**80dp**（`NavigationBarTokens.TallContainerHeight`）；紧凑变体 64dp（`ContainerHeight`）。
- active indicator：**56 × 32dp，CornerFull**；icon 24dp；icon 与 label 间距 4dp；label 用 labelMedium；容器色 `SurfaceContainer`，指示器 `SecondaryContainer`，选中图标 `OnSecondaryContainer`，未选中 `OnSurfaceVariant`。
- 出处：[NavigationBarTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/NavigationBarTokens.kt)、[NavigationBarVerticalItemTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/NavigationBarVerticalItemTokens.kt)。

### 3.3 FAB 使用判据与尺寸

- 尺寸：small **40**、standard **56**、medium **80**、large **96**（dp，正方形）；extended 高 **56**、圆角 16。出处：[FabBaselineTokens](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FabBaselineTokens.kt)、[FabSmall](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FabSmallTokens.kt)/[Medium](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FabMediumTokens.kt)/[Large](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FabLargeTokens.kt)。
- **判据**：① 该操作是当前页面**唯一/最高频**的正向动作；② 不需要用户先填一堆字段（表单提交用底部按钮）；③ 一屏只一个 FAB。列表页里「新建/导入」适合 FAB；详情页的「保存」不适合。

### 3.4 bottom sheet

- **modal**：`ModalBottomSheet`，遮罩 scrim，用户必须处理或关闭；顶部圆角 **28dp（CornerExtraLargeTop）**；drag handle **32 × 4dp**。**standard**：常驻、与内容并列，无 scrim。
- **detents（停靠档）**：Compose 用 `rememberModalBottomSheetState(skipPartiallyExpanded = false)` 得到「半展开 + 全展开」两档；`SheetState` 的锚点由 `sheetPeekHeight` 决定，`sheetPeekHeight = 0` 会**关闭** partiallyExpanded 锚点（1.5.0-alpha14 修）。
- 出处：[SheetBottomTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/SheetBottomTokens.kt)、[M3 bottom sheets](https://m3.material.io/components/bottom-sheets/overview)、`compose-material3` 1.5.0-alpha14 发布说明。

### 3.5 chip / card / segmented button

| 组件 | 关键数值 | 判据 |
| --- | --- | --- |
| chip | 高 **32dp**；选中 shape=full、未选中 **12dp**、按下 8dp；描边未选中 **1dp outlineVariant**、选中 0dp；leading icon 18dp；文字 labelLarge | assist=触发动作；filter=筛选（多选/单选，必须显示选中态）；input=用户输入实体；suggestion=建议。**不要**当状态徽标用 |
| card（filled） | 圆角 12dp，容器 `surfaceContainerHighest`，无阴影 | 默认选择 |
| card（elevated） | 圆角 12dp，容器 `surfaceContainerLow`，elevation **1dp** | 需要「浮起」语义时（拖拽/悬浮） |
| card（outlined） | 圆角 12dp，**1dp outlineVariant** 描边，容器 surface | 信息块要边界但不想加色块 |
| segmented button | 高 **40dp**（= `ButtonSmallTokens.ContainerHeight`，经 `ButtonDefaults.MinHeight` 传入），外框 full，单选/多选；首尾半圆 | 2–5 个互斥选项的轻量切换 |

出处：[ChipsTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ChipsTokens.kt)、[FilledCardTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FilledCardTokens.kt)、[ElevatedCardTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ElevatedCardTokens.kt)、[OutlinedCardTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/OutlinedCardTokens.kt)、[M3 chips](https://m3.material.io/components/chips/overview)、[M3 cards](https://m3.material.io/components/cards/overview)、[M3 segmented buttons](https://m3.material.io/components/segmented-buttons/overview)。

### 3.6 button 尺寸档（Expressive 才有的一整套）

| 档 | 高度 | 说明 |
| --- | --- | --- |
| xSmall | **32dp** | 表格行内紧邻操作 |
| small（= `Button()` 默认） | **40dp** | 基线填充按钮；`ButtonDefaults.MinHeight` 在精准指针（鼠标）下降为 **36dp** |
| medium | **56dp** | 大点击区、底部主操作 |
| large | **96dp** | 强引导（极少数） |
| xLarge | **136dp** | 展示型，基本不用 |

出处：[ButtonXSmall/Small/Medium/Large/XLargeTokens](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ButtonSmallTokens.kt)、[Button.kt `MinHeight`](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Button.kt)。
**注意**：M3 没有 48dp 的按钮档。48dp 是 Android 无障碍的**触控目标**下限（见 §5、§6），不是按钮视觉高度——这正是本项目 `buttonHeight = 48dp` + `Button(heightIn(min = ...))` 的理论依据，也解释了为什么不能直接吃 M3 默认（默认会变 40dp）。

### 3.7 snackbar vs dialog

- Snackbar 时长：`Short = 4000ms`、`Long = 10000ms`、`Indefinite`；**带 actionLabel 时默认 `Indefinite`**（必须让用户看完）。出处：[SnackbarHost.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SnackbarHost.kt)、[M3 snackbar](https://m3.material.io/components/snackbar/overview)。
- 判据：**可撤销的轻量结果** → snackbar（如「已删除，撤销」）；**需要决策/不可撤销/需输入** → dialog（[M3 dialogs](https://m3.material.io/components/dialogs/overview)）。Snackbar 不承载超过 1 个动作。

### 3.8 switch vs checkbox

- switch 轨道 **52 × 32dp**，滑块 16dp（关）/ 24dp（开）/ 28dp（按下）；checkbox 视觉 18dp + 48dp 触控。出处：[SwitchTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/SwitchTokens.kt)、[CheckboxTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/CheckboxTokens.kt)。
- 判据：**立即生效的设置项** → switch（改了马上起作用）；**一组待提交的选择** → checkbox。二者不可互换，也不能用 switch 表达「多选列表」。

---

## 4. 动效

### 4.1 motion physics（spring token，全部是 stiffness / dampingRatio）

| 场景 | Standard 方案 | Expressive 方案 |
| --- | --- | --- |
| spatial · default | 700 / 0.90 | **380 / 0.80** |
| spatial · fast | 1400 / 0.90 | **800 / 0.60** |
| spatial · slow | 300 / 0.90 | **200 / 0.80** |
| effects · default | 1600 / 1.00 | 1600 / 1.00 |
| effects · fast | 3800 / 1.00 | 3800 / 1.00 |
| effects · slow | 800 / 1.00 | 800 / 1.00 |

出处：[StandardMotionTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/StandardMotionTokens.kt)、[ExpressiveMotionTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ExpressiveMotionTokens.kt)、[MotionScheme](https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme)、[M3 motion physics 说明](https://m3.material.io/styles/motion/overview/how-it-works)。
**spatial vs effects 的分法**：改大小/位置/形状（bounds、offset、size）用 `*SpatialSpec`；只改颜色/透明度用 `*EffectsSpec`（effects 的 dampingRatio 恒为 1.0，即不过冲）。
**材料 1.4.0 起所有 M3 组件都走 `MaterialTheme.motionScheme`**（发布说明原文：「Material 3 components are now using the new MotionScheme to define their motion」）；`motionScheme` 直到 1.5.0-alpha15（2026-02-25）才「Graduate motion scheme from experimental」。

### 4.2 duration tokens（毫秒）

| 档 | 1 | 2 | 3 | 4 |
| --- | --- | --- | --- | --- |
| short | 50 | 100 | 150 | 200 |
| medium | 250 | 300 | 350 | 400 |
| long | 450 | 500 | 550 | 600 |
| extraLong | 700 | 800 | 900 | 1000 |

出处：[MotionTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/MotionTokens.kt)、[M3 easing & duration tokens](https://m3.material.io/styles/motion/easing-and-duration/tokens-specs)。

### 4.3 easing 曲线（cubic-bezier 实值）

| 曲线 | 值 | 用途 |
| --- | --- | --- |
| emphasized | `(0.2, 0, 0, 1)` | 主要转场（配 medium2/medium3） |
| emphasized decelerate | `(0.05, 0.7, 0.1, 1)` | **入场** |
| emphasized accelerate | `(0.3, 0, 0.8, 0.15)` | **退场** |
| standard | `(0.2, 0, 0, 1)` | 通用（注意：与 emphasized 同值） |
| standard decelerate | `(0, 0, 0, 1)` | 入场 |
| standard accelerate | `(0.3, 0, 1, 1)` | 退场 |
| legacy standard | `(0.4, 0, 0.2, 1)` | 旧版（M2 手感） |
| legacy accelerate / decelerate | `(0.4, 0, 1, 1)` / `(0, 0, 0.2, 1)` | 旧版 |
| linear | `(0, 0, 0, 1)` | 进度类 |

出处同 4.2。**注意**：token 里 `EasingStandardCubicBezier == EasingEmphasizedCubicBezier == (0.2,0,0,1)`，真正带「M2 手感」的是 `EasingLegacy*`。

### 4.4 共享轴（shared axis）适用场景

- 三轴含义：**X 轴**＝同层级、并列集合间的前进/后退；**Y 轴**＝上下级（进入详情/返回）；**Z 轴**＝同一位置的放大（FAB → 全屏页、卡片 → 详情）。[M3 transition patterns](https://m3.material.io/styles/motion/transitions/transition-patterns)、[applying transitions](https://m3.material.io/styles/motion/transitions/applying-transitions)
- 建议组合：X/Y 用 `emphasized decelerate + medium2(300ms)` 入场、`emphasized accelerate + short4(200ms)` 退场，并让新旧内容 30ms 交叉（避免同帧双动）。
- Compose 现状：**没有内置 `SharedAxis`**（`androidx.compose.animation` 无此 API），需用 `AnimatedContent` + `slideIn/OutHorizontally` + `fadeIn/Out` 自行组合；`material-motion` 的 Compose 移植版维护状态**待核实**。

---

## 5. 平台演进（Android 15 / 16）

| 变更 | 事实 | 出处 |
| --- | --- | --- |
| edge-to-edge 强制 | **targetSdk ≥ 35（Android 15）时，在 Android 15 设备上默认边到边**；`windowOptOutEdgeToEdgeEnforcement` 是唯一逃生口 | [behavior-changes-15](https://developer.android.com/about/versions/15/behavior-changes-15) |
| 逃生口关闭 | **targetSdk ≥ 36（Android 16）跑在 Android 16 上，`windowOptOutEdgeToEdgeEnforcement` 被弃用且失效**，无法再退出边到边；targetSdk 36 + Android 15 设备仍可用 | [behavior-changes-16](https://developer.android.com/about/versions/16/behavior-changes-16) |
| 系统栏默认 | 手势导航栏透明、底部偏移取消；3 键导航 80% 不透明；状态栏透明；`setStatusBarColor`/`setNavigationBarColor` 在 15 上失效 | behavior-changes-15 |
| predictive back | **targetSdk ≥ 36 且运行在 Android 16+ 设备上时，预测式返回动画（back-to-home / cross-task / cross-activity）默认开启**，且 `onBackPressed()` 不再调用、`KEYCODE_BACK` 不再派发；仍可 `android:enableOnBackInvokedCallback="false"` 临时关闭 | behavior-changes-16 |
| 触控目标 | **≥ 48 × 48dp**（"Larger is even better"）；Compose 的 Button/IconButton/ListItem 已内置 | [DAC accessibility](https://developer.android.com/guide/topics/ui/accessibility/apps)、[api-defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults) |
| 字体缩放 200% | Android 14 起支持**非线性**放大到 200%：大字缩放比例低于小字，因此「4sp + 4sp」在 200% 下不再等于 8sp；必须实测不截断 | [Android 14 features](https://developer.android.com/about/versions/14/features) |
| 动态取色（Material You） | Android 12(API 31)+；Compose `dynamicLightColorScheme(context)` / `dynamicDarkColorScheme(context)`；另有 U+ 的**对比度控制**（Contrast Control） | [DAC dynamic colors](https://developer.android.com/develop/ui/views/theming/dynamic-colors)、MDC Color.md（Contrast Control 章节） |

**edge-to-edge 在 Compose 的正确姿势**：`enableEdgeToEdge()` → `Scaffold` 用默认 `contentWindowInsets`（不要清零）→ 滚动容器用 `WindowInsets.safeDrawing` / `WindowInsets.systemBars.only(WindowInsetsSides.Bottom)` 处理底部被导航栏遮挡的内容。文档：[insets](https://developer.android.com/develop/ui/compose/layouts/insets)。

---

## 6. 无障碍

| 项 | 要求 | 出处 |
| --- | --- | --- |
| 对比度 | 文字 < 18sp（或粗体 < 14sp）→ **≥ 4.5:1**；其余 → **≥ 3:1** | [DAC accessibility](https://developer.android.com/guide/topics/ui/accessibility/apps) |
| 触控 | ≥ 48 × 48dp，可用 `Modifier.minimumInteractiveComponentSize()` / `LocalMinimumInteractiveComponentSize` | 同上 + [api-defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults) |
| 语义合并 | 一行「标签 + 值 + 图标」合并成一个可聚焦节点：`Modifier.semantics(mergeDescendants = true) { }`；反向清空用 `clearAndSetSemantics { }` | [semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics) |
| 焦点顺序 | 默认按组合顺序；需要干预时用 `Modifier.focusProperties { next/down = ... }`，或用 `traversalIndex` 重排 | 同上 |
| 状态不靠颜色 | 必须同时有文字/图标/形状（对齐 M3「color is not the only carrier」） | [M3 color contrast](https://m3.material.io/foundations/designing/color-contrast) |
| 动态状态播报 | 进度/选中态用 `stateDescription`，避免整块重播 | semantics 文档 |

TalkBack 相关的工程习惯：每个可点元素给一个**完整句子**的 `contentDescription`（「返回战争列表」而非「返回」）；纯装饰图标 `contentDescription = null`；列表项合并后不要在子节点重复描述。

---

## 7. 「数据密集型工具 App」用 M3 会臃肿的 8 个来源

1. **tonalElevation + shadowElevation 双叠加**：Surface 混色 8%–13% primary 再叠阴影 → 同一层级看起来「脏」。→ 只选一种：要么容器色阶，要么 1dp 阴影。
2. **默认 12dp 圆角铺满列表**：一屏 8 个卡片 = 16 个圆角 + 16 段描边。→ 列表项用 `CornerNone`（0dp）+ 分割线。
3. **tertiary 色被当「信息色」**：tertiary 是对比强调，滥用会让三张统计卡互相抢注意力。
4. **chip 做成胶囊**（选中 full）：胶囊在高密度表格里吞掉 8dp 纵向空间，且 32dp 高 > 表格行高。
5. **expressive motion**（spatial dampingRatio 0.6–0.8 会过冲）用在列表/表格上 → 数字跳动发虚；数据界面只用 effects 曲线 + standard。
6. **大标题 top app bar（112/152dp）**：直接吃掉 320dp 小屏 1/3 高度。→ small（64dp）或 56dp 自定义。
7. **FAB + bottom bar + snackbar 三件套常驻**：一屏三个悬浮层，遮挡数据行。
8. **动态取色**：品牌语义色（成功/警告/危险）被系统调色板改写，破坏「星数/出刀」的固定色彩语义。

**克制型 M3 的正确裁剪**（有据可依，非个人口味）：
- elevation 统一 Level0（0dp），层级只用 `surface` / `surfaceContainer` 两档（[Elevation overview](https://m3.material.io/styles/elevation/overview) 允许 Level0 作为基线）。
- shape 收敛到 **4（小标签）/ 8（按钮）/ 12（卡片）** 三档，列表与表头 0dp。
- 不使用 `tertiary`；`secondary` 只给「选中态容器」，不再造第三强调色。
- 动效只用 `defaultSpatialSpec`（700/0.9）与 `fastEffectsSpec`（3800/1.0），且时长 ≤ 300ms；禁用过冲。
- 组件白名单：list item（56/72）、outlined card、filter chip（仅筛选页）、segmented button、snackbar、dialog、`ModalBottomSheet`（单 detent）；黑名单：hero carousel、FAB menu、expressive top app bar、大标题折叠。

---

## 8. 对 COC 战报工具（Android/Compose）的可借鉴点

> 现状核对范围：`docs/UI-DESIGN-SPEC.md` v1.0、`core/ui/theme/{Color,Type,Dimens,Shape,Theme}.kt`、`core/ui/components/*`、`app/build.gradle.kts`、`WarToolApp.kt`、`MainActivity.kt`。只列确有缺口项。

**1. `secondary`/`tertiary` 语义错位**
- 现状问题：`Color.kt` 里 light `secondary = #5B7265`、dark `secondary = textSecondary`（#A6B0A7），`secondaryContainer = primaryContainer`，`tertiary = info` 色。M3 中 `secondaryContainer` 是 **NavigationBarItem 选中指示器默认色**，`secondary` 是 1.4.0 起的**选中标签文字色**；用「次要文字灰」当 accent，在深色下贴着 `surface(#202722)` 对比不足，且 1.4.0 升级后导航栏选中态会变形。
- 规范依据：§1.1 配对表 + §0.2「1.4.0 选中标签色改 `secondary`」。
- 落到本项目：`Color.kt` 深色主题把 `secondary` 提亮到 tone-80 级（与 `primary` #91B59C 同亮度带），`secondaryContainer` 单独给一个 `#2E4136` 级容器色；`tertiary` 保留但**全项目零引用**（grep 守卫）。
- 风险：导航栏现有选中态视觉变化，需要真机浅/深对比截图入档。

**2. `surfaceContainer*` 五档被压成两档**
- 现状问题：light 里 `surfaceContainer = surfaceContainerHigh = surfaceContainerHighest = #F0EFE8`；dark 里 high/highest 同为 `#29332C`。M3 的层级语义（94/92/90 与 12/17/22）全部塌陷，`ModalBottomSheet`、`Menu`、`Dialog` 的默认容器色会与页面同色，浮层无边界。
- 规范依据：§1.2 five-tier container tone；[MDC Color.md](https://github.com/material-components/material-components-android/blob/master/docs/theming/Color.md)「as of 1.11.0-alpha02 components use tonal surface roles instead of elevation overlays」。
- 落到本项目：给 `surfaceContainerHigh`（dialog/menu/sheet）与 `surfaceContainerHighest`（card filled）各补一个 tone 差 ≥ 3 的色值，light 建议 `#EDECE4` / `#E7E6DE`，dark `#252E28` / `#2B352E`；同时把 `tonalElevation` 全项目固定 0。
- 风险：卡片/浮层观感变化，需重跑 `DesignSystemGalleryActivity` 浅/深截图；不要同时动 `shadows`。

**3. `topBarHeight = 56dp` 定义了却零引用，且与真实高度不符**
- 现状问题：`Dimens.kt` 的 `CocWarSizes.topBarHeight = 56.dp` 在 `app/src/main/java/` 下 **grep 零引用**；`AppTopBar` 直接调用裸 `TopAppBar`，真实高度是 token 里的 **64dp**（`AppBarSmallTokens.ContainerHeight`）。同一份代码里 token 说 56、渲染是 64，任何按 56dp 预留空间的页面（详情页吸顶区、滚动定位）都会差 8dp。
- 规范依据：§3.1 small top app bar = 64dp。
- 落到本项目：二选一——① 删掉 `topBarHeight` token（承认用 M3 的 64dp）；② 在 `AppTopBar` 里显式 `Modifier.height(sizes.topBarHeight)`，把 56dp 变成事实。推荐 ②：56dp 是 UI-SPEC 6.3 的既定意图，且给 320dp 小屏多让出 8dp；改完必须把该 token 变成真引用（否则 `DesignTokenGuardTest` 之外没人会发现它又变回死值）。
- 风险：`AppTopBar` 内 `titleLarge`(22/28) 垂直居中要跟着调；未来若用 `enterAlways` 折叠，固定高度会与折叠动画冲突（本项目不折叠，避开）。

**4. 禁用态没有 token，深色下会变成「第三种灰」**
- 现状问题：`CocWarColors` 没有 disabled 语义色，`PrimaryButton`/`SecondaryButton`/`StatusChip` 的禁用态依赖 M3 的 alpha 叠色（容器 0.10、内容 0.38）。按本项目深色 `onSurface #E8EDE8` 叠 0.38 到 `surface #202722` 手算 ≈ **#6C726D**，与 surface 对比约 **3.0:1**——达标但对数据表偏弱，且与 `textSecondary #A6B0A7`（对 surface 约 7.5:1）跨度太大，禁用态读起来像「第三种灰」而不是「同一种文字的降级」。
- 规范依据：§1.3（disabled 内容 0.38 / 容器 0.10）与 §6 对比度（≥3:1 是底线，4.5:1 是常规文字线）。
- 落到本项目：在 `CocWarColors` 里加 `disabledContent` / `disabledContainer` 两个**显式**色值（不靠 alpha 叠色），深色建议 `#7A837C` 级（对 surface ≈4.5:1，比默认更可读），浅色 `#A9ADA4` 级；让两个按钮与 `StatusChip` 引用；在 `UI-DESIGN-SPEC` 9 章 Disabled 小节写明「禁用 ≠ 低对比」。
- 风险：禁用态若对比过高会「看起来能点」，需要在按钮与 chip 上分别取不同档（按钮偏灰、chip 偏浅）；改完要重跑浅/深对比度检查。

**5. 类型只有 11 档，缺 4 档导致组件回落默认字体**
- 现状问题：`Type.kt` 定义了 displayLarge、headlineLarge/Medium、titleLarge/Medium、bodyLarge/Medium/Small、labelLarge/Medium/Small，**缺** `displayMedium`、`displaySmall`、`headlineSmall`、`titleSmall`。任何使用这 4 档的 M3 组件（如 expressive list item、`LargeTopAppBar`、dialog 标题在部分变体）会落回 **M3 默认 Roboto 22/16sp**，与自有字体族不一致。
- 规范依据：§1.4 15 档表。
- 落到本项目：补齐 4 档（值可直接取官方 45/52、36/44、24/32、14/20）；`CocWarNumericStyles` 不动（数字等宽是独立诉求）。
- 风险：补档不会被现有页面自动使用，属低风险增量；但要防止有人用 displayMedium 做统计大数（应继续走 `CocWarNumericStyles`）。

**6. 圆角体系与 M3 shape scale 语义对不上**
- 现状问题：`Shape.kt` 用 6/8/10/12/16/24 六档且映射到 `Shapes.extraSmall..extraLarge`（`extraSmall = 6dp`、`medium = 12dp`、`extraLarge = 24dp`）。M3 的 shape scale 是 4/8/12/16/28 + full；`bottomSheet` 用 24dp 而 modal bottom sheet 官方是 **28dp**，`extraSmall` 6dp 在 M3 里没有对应档。
- 规范依据：§1.5 shape table（xs 4 / s 8 / m 12 / l 16 / xl 28 / full）。
- 落到本项目：`tag` 6→4dp、`bottomSheet` 24→**28dp**（只改 `CocWarShapeTokens`，屏幕代码无需改）；`input` 10dp 保留（自有语义，M3 无输入框圆角 token，用 4dp 外框）。
- 风险：`StatusChip` 高度只有 26dp，4dp 圆角在高 26dp 的胶囊里视觉上更「方」，需要 picker 对比；`bottomSheet` 若现有页面已经按 24dp 画了顶部对齐，要一起改。

**7. 全项目零动效 token，升级 material3 会「被动换手感」**
- 现状问题：`grep` 全仓 `animate|tween|spring` 只命中 `Arrangement.SpaceBetween` 之类的假阳性——说明**没有任何显式动效**，所有动画都来自 1.3.2 的组件默认值。material3 **1.4.0 起所有组件改走 `MotionScheme`**，升级到 1.4.0 会整体换手感（这正是「沉默变更」）。
- 规范依据：§4.1（standard 700/0.9）与 §0.1（1.4.0 变更点）。
- 落到本项目：在 `CocWarToolTheme` 里显式 `motionScheme = MotionScheme.standard()`（**注意 1.4.0 下需 `@OptIn(ExperimentalMaterial3ExpressiveApi::class)`，1.5.0 才去实验**），并新增 `Motion.kt` 暴露 `CocWarMotion.fast/emphasized` 两个 spec；列表增删、筛选切换、`AnimatedVisibility` 统一取这两档。
- 风险：`MotionScheme` 在 1.3.2 不存在 → 必须先升 BOM（见 §9 第 2 步），属于有依赖顺序的改动。

**8. 320dp 小屏只靠边距，没有 size class 分支**
- 现状问题：`pageHorizontalPadding(screenWidthDp: Int)` 只分 16/20/24 三档，全项目无 `WindowSizeClass`；`WarToolApp.kt` 里 `contentWindowInsets = WindowInsets(0, 0, 0, 0)` 把脚手架默认 insets 清零，等于要求每个页面自己处理状态栏/导航栏——320dp 小屏 + 边到边时最容易出「内容被手势条压住」或「顶栏贴到状态栏」。项目已 `enableEdgeToEdge()` 且 `targetSdk = 35`，这条是**现在就可能踩**的，不是升级才踩。
- 规范依据：§2.2 断点表（compact < 600dp）+ §5 edge-to-edge（不要清零 `contentWindowInsets`）。
- 落到本项目：① 恢复 `Scaffold` 默认 `contentWindowInsets`，只对全屏图片/OCR 对照页显式 `WindowInsets(0)`；② 用 `androidx.window.core.layout.WindowSizeClass` 或 `calculateWindowSizeClass()` 在 `WarToolApp` 顶层判定 compact/medium，仅在 **expanded 及以上**（≥840dp）为「成员表 / 统计」启用双栏，其他保持单栏。
- 风险：新增 `material3-window-size-class`/`window` 依赖，**与「不新增依赖」红线冲突** → 需先走文档变更（PRD/UI-SPEC）+ 依赖审批，或退化为「按 `LocalConfiguration.screenWidthDp` 手判 600/840」，零依赖。

**9. `material-icons` 依赖会在升级时断裂**
- 现状问题：`AppTopBar` 等 import `androidx.compose.material.icons.Icons` / `AutoMirrored.Filled.ArrowBack`。material3 **1.4.0 起不再传递依赖 `material-icons-core`**（发布说明明说「no longer recommended」「removed from the latest Material 3 library release」）。
- 规范依据：§0.2 第 2 行。
- 落到本项目：升级 BOM 时同步在 `libs.versions.toml` 显式加 `material-icons-core`（最省事）或迁移到 Material Symbols 矢量 XML（更彻底，但要逐个替换 icon 引用，工作量按 icon 数计）。
- 风险：漏加会在升级后编译失败；迁移 Symbols 会改变图标视觉重量（stroke vs fill），需与 `StarRating` 的空心/实心星一起回归。

**10. `StatusChip` 26dp / M3 chip 32dp，语义也不是 chip**
- 现状问题：`CocWarSizes.chipHeight = 26.dp`，是「状态徽标」（Neutral/Positive/Warning/Danger/Info/Selected 六种 tone）。M3 的 chip 是**交互控件**（assist/filter/input/suggestion），高 32dp，形态上选中 pill、未选中 12dp 圆角。用 M3 `Chip` 语义承载徽标会造成 TalkBack 播报「按钮」。
- 规范依据：§3.5 chip 表 + 判据。
- 落到本项目：`StatusChip` 保持自定义（26dp 是对的，因为在成员表行内），但**明确写进 UI-SPEC 8 章：StatusChip ≠ M3 Chip，禁止在状态徽标场景改用 `AssistChip`**；筛选页的年份/类型筛选用真正的 `FilterChip`（32dp、选中 pill），并把两个组件的 token 分开（现都叫 chip，容易误用）。
- 风险：命名冲突引发的误用是长期成本，改文档即可，代码零风险。

**11. 触控目标：12dp 星数与 26dp chip 是可读性资产，但不该变成热区**
- 现状问题：`starSizeCompact = 12dp`（成员表一行要塞 6 颗星）、`chipHeight = 26dp`——两个尺寸都是为密度服务的**视觉尺寸**，不是触控尺寸。目前星数/状态都是只读（安全），但一旦某个页面把星数做成可点（改分、纠错），12dp 图标直接进 `IconButton` 会既放不下又抢点击。
  已做对、不要改：`MonthPickerDialog` 的年切换用 `IconButton + heightIn(min = sizes.minTouchTarget)`，`PrimaryButton` 用 `heightIn(min = 48dp)`，都把视觉与热区分开了。
- 规范依据：§5「触控目标 ≥ 48×48dp，Larger is even better」+ §6。
- 落到本项目：定一条规范——**小于 32dp 的视觉元素一律不可直接成为点击目标**，必须由 48dp 的父容器承接（`Modifier.minimumInteractiveComponentSize()`）；可编辑场景改为「点击整行 → 进入编辑态」，星数保持只读展示。
- 风险：把「点星改分」变成两次点击，交互略长；但避免了 12dp 热区与行内互相抢点击。

**12. 无障碍：标题跳转缺失 + 200% 字体下数值被省略号截断**
- 现状问题：① `SectionHeader` 没有 `Modifier.semantics { heading() }`，TalkBack 的「按标题导航」在长页面（成员表、统计三视图、赛季轮换）失效；② `StatItem` 的数值是 `maxLines = 1` + `overflow = Ellipsis`，在 320dp × fontScale 200% 下「有效贡献 / 大数字」会被省略成「1,234…」——**这正好踩中「200% 必须不截断」的硬要求**；③ 全项目无 `stateDescription`（选中/加载/进行中状态只能靠朗读文本）。
  已做对、不要改：`StatItem` / `StarRating` 都用 `clearAndSetSemantics { contentDescription = ... }` 把「标签+值+单位」合成一句；`LoadingState` 用 `semantics(mergeDescendants = true)`；`StatusChip` 已 `mergeDescendants`。**但 `StarRating` 的描述只有「3 / 3 星」，没有口径词**（PRD 4.7 要求区分「有效贡献 / 原始攻击星数」），视觉上没有歧义（旁边有列头），读屏时会歧义——这是无障碍侧的口径漏洞。
- 规范依据：§6 语义表 + §5「Android 14 起非线性放大到 200%，必须实测不截断」。
- 落到本项目：`SectionHeader` 加 `heading()`；`StatItem` 在 `LocalDensity.current.fontScale >= 1.5` 时把 `maxLines` 放宽到 2 并允许 `TextOverflow.Visible`（或升级后用 1.4.0 的 `Text(autoSize = TextAutoSize.StepBased(...))` 自适应缩字号）；给 `PrimaryButton` 的加载态补 `stateDescription = "加载中"`。补 3 条 TalkBack 冒烟：统计总览扫读、成员表一行、战报列表一行。
- 风险：`autoSize` 在 1.3.2 不存在（需 1.4.0）→ 与 §9 的 BOM 升级有顺序依赖；`heading()` 会让 TalkBack 焦点粒度变粗，需要习惯调整；放宽 `maxLines` 会改变统计卡片高度（栅格对齐要复核）。

**附（非借鉴点，本项目的「过度设计」黑/白名单，承接 §7）**
- 必弃：FAB+navbar 常驻、hero/carousel（本项目无内容流）、`LargeTopAppBar`(152dp)、expressive motion（0.6 damping 过冲）、`tertiary` 第三强调色、动态取色（破坏「星数/出刀」固定语义）、`surfaceContainerHighest` 卡片铺满列表、`Chip` 胶囊做徽标。
- 必留：`Modifier.minimumInteractiveComponentSize()`、`surfaceContainer` 两级层级、`outlineVariant` 1dp 分割、`Snackbar` 撤销、`ConfirmDialog`（危险操作）、`labelMedium` 12sp 做表格头。
- 依据：§7 八条来源 + 各自的 token 数值。此清单应原样抄进 `UI-DESIGN-SPEC.md` 第 8 章，作为「禁止使用组件」一节。

---

## 9. 升级路线（把上面结论串成可执行顺序）

1. **先文档**：把 §8 的 1/2/6/10 与末尾黑白名单落进 `UI-DESIGN-SPEC.md`（颜色语义、shape 4/8/12/28、StatusChip≠Chip、过度设计清单），拿到评审后再动代码（遵守「先补文档再写代码」）。
2. **BOM 升级**：`2025.06.01 → 2026.09.00`（或届时 latest），同步显式加 `material-icons-core`；验证点：`TopAppBar` 高度、`NavigationBarItem` 选中色、`ModalBottomSheet` 容器色、Chip 圆角。
3. **Motion**：加 `MotionScheme.standard()` + `CocWarMotion` 两档（1.4.0 需 OptIn）。
4. **edge-to-edge 回归**：恢复 `Scaffold` 默认 insets，跑 320dp × 200% 字体 × 浅/深 四种组合的截图矩阵。
5. **size class**：先零依赖手判 600/840，只在 expanded 上做双栏，避免触发「不新增依赖」红线。

---

## 10. 待核实清单（不在本文下结论）

- M3 网页版 disabled 容器透明度是 12% 还是 10%（正文不可抓取，token 为 0.10）。
- MDC-Android（Views）对 M3 Expressive 的支持版本与是否 stable。
- `material-motion` Compose 移植库的维护状态与是否被官方推荐。
- M3 Expressive 的 color roles 是否新增角色（1.5.0 `expressiveLightColorScheme` 的具体差异未逐值核对）。
- window size class 的 pane 数在 M3 正文中的原始表述（本文 pane 数取自 DAC list-detail 行为描述）。
