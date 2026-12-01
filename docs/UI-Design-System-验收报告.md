# UI Design System 验收报告（Compose）

| 项 | 内容 |
|---|---|
| 阶段 | 暂停功能开发 · UI 基础设施（Design System v1） |
| 依据 | `docs/UI-DESIGN-SPEC.md` v1.0（Paper-like Minimalism / Material 3） |
| 版本 | 应用版本保持 0.3.0（本次不新增业务功能）（历史快照；当前 0.12.0-beta.1 / versionCode 29） |
| 验证 | `assembleDebug` ✅；全量测试 **555 / 0 失败 / 0 跳过**（当时全量；当前全量 1376；其中 Design System 新增 34）；真机画廊浅/深截图 ✅ |
| 范围 | 只新增/改造 `core/ui/**` 与 debug-only 画廊；未改业务页面、ViewModel、数据库、Repository、备份/导入链路 |
| **v2.0 变更（2026-11）** | 本文记录的 **v1 视觉基线（绿色纸感）已作废**。现行基线为 [UI-DESIGN-SPEC v3.3](UI-DESIGN-SPEC.md)（暖砂 · 墨玉 + 5 槽导航 + 卡片最多两层）；v2.x 的中性白 / 墨黑 / 单一蓝只作过渡记录，换向过程与验证见 [UI 重构 v2.0 报告](UI重构-v2.0-报告.md)；本文其余内容仍适用于组件架构、Preview 与测试约定 |

---

## 1. 完成清单（对照任务要求）

| # | 要求 | 状态 | 证据 |
|---|---|---|---|
| 1 | 完整浅色/深色 Color Scheme | ✅ | `theme/Color.kt`：Material 3 `ColorScheme` 角色 + 扩展语义色 `CocWarColors`（success/warning/info/border/star…）；规范色值逐项落地 |
| 2 | 统一 Typography | ✅ | `theme/Type.kt`：Display 32 / Headline 26·22 / Title 18·16 / Body 16·14·12 / Label 14·12·11；中文系统字体；`CocWarNumericStyles` 等宽数字（`tnum`） |
| 3 | Shapes 与间距 Token | ✅ | `theme/Shape.kt`（6/8/10/12/16/24 + 圆形）、`theme/Dimens.kt`（Space 4–40、按钮/图标/触控/星标等尺寸、`pageHorizontalPadding` 16/20/24） |
| 4 | 主题切换（浅/深/跟随系统） | ✅ | `CocWarToolTheme(themeMode)` 保留既有签名；`CocWarToolTheme(darkTheme)` 供 Preview/测试显式指定；`ThemeMode` 持久化链路未改 |
| 5 | 11 个基础公共组件 | ✅ | 见第 2 节清单，全部 `core/ui/components/` |
| 6 | 所有公共组件 Compose Preview | ✅ | 33 个 `@Preview`（3 文件），每个组件至少浅/深各一 |
| 7 | 至少浅色/深色预览 | ✅ | 全部组件双主题；另有浅/深 Gallery 总览 |
| 8 | 真实 Design Token，无重复硬编码 | ✅（范围：`core/ui`） | 组件内无十六进制颜色、无 `fontSize`、无 `RoundedCornerShape(x.dp)`；唯一色值集中在 `Color.kt`，尺寸集中在 `Dimens.kt`。**本行原描述只覆盖 `core/ui`，feature 层的偏差与整改见第 6 节** |
| 9 | 检查不同屏幕宽度 | ✅ | Preview 320/411/800dp；Robolectric 测试三种宽度真实渲染；Gallery 预览三宽度 |
| 10 | 不影响现有业务架构 | ✅ | 只动 `core/ui`；主题入口签名兼容；全量 555 测试（含导入/列表/详情/备份）全绿（当时全量；当前 1376）；业务页面零改动 |

---

## 2. 组件清单

包名：`com.cocwar.next.core.ui.components`。所有组件只读取 `MaterialTheme` / `LocalCocWarColors` / `LocalSpacing` / `LocalCocWarShapes` / `LocalCocWarSizes` / `CocWarNumericStyles`。

| # | 组件 | 文件 | 关键参数 | 状态/边界 | Token 使用 |
|---|---|---|---|---|---|
| 1 | **AppTopBar** | AppTopBar.kt | `title`、`onNavigateBack?`、`backContentDescription`、`actions` | 带/不带返回；长标题省略 | surface/onSurface、titleLarge、48dp IconButton |
| 2 | **PrimaryButton** | PrimaryButton.kt | `text`、`onClick`、`enabled`、`loading`、`leadingIcon?`、`fillMaxWidth` | 正常/禁用/加载中（防重复点击） | primary/onPrimary、button shape、buttonHeight、spacing |
| 3 | **SecondaryButton** | SecondaryButton.kt | `text`、`onClick`、`enabled`、`leadingIcon?`、`fillMaxWidth` | 正常/禁用/并排对齐 | primary、outline、borderWidth、button shape |
| 4 | **StatusChip** | StatusChip.kt | `label`、`tone: StatusTone`（6 种）、`leadingIcon?` | Neutral/Positive/Warning/Danger/Info/Selected | 扩展语义容器色 + labelSmall + tag shape |
| 5 | **SectionHeader** | SectionHeader.kt | `title`、`subtitle?`、`action?` | 仅标题/副标题/右侧操作 | titleMedium、bodySmall、textSecondary |
| 6 | **StatItem** | StatItem.kt | `label`、`value`、`unit?`、`caption?`、`emphasis`、`tone: StatTone` | 普通/强调/带单位/带口径/4 种 tone | `CocWarNumericStyles`、title/body 角色、扩展语义色 |
| 7 | **StarRating** | StarRating.kt | `stars`、`maxStars`、`label?`、`starSize`、`showCount` | 0–3 星；「有效贡献」「原始攻击星数」口径标签；读屏语义 | star/starEmpty、starSize、starStrokeWidth、numeric label |
| 8 | **EmptyState** | EmptyState.kt | `title`、`description`、`icon`、`actionLabel?`、`onAction?` | 中性空态；有/无动作 | surfaceSecondary、textTertiary/Secondary、stateIconSize、SecondaryButton |
| 9 | **LoadingState** | LoadingState.kt | `message`、`compact` | 页面级/紧凑行内 | primary、buttonProgressStroke、bodyMedium |
| 10 | **ErrorState** | ErrorState.kt | `message`、`title`、`icon`、`retryLabel`、`onRetry?` | 有/无重试；与空态视觉区分 | error/errorContainer、SecondaryButton |
| 11 | **ConfirmDialog** | ConfirmDialog.kt | `title`、`message`、`confirmLabel`、`onConfirm`、`onDismiss`、`dismissLabel`、`destructive`、`confirmEnabled` | 普通/破坏性/禁用确认 | surface、error 容器按钮、titleLarge/bodyMedium、48dp |

设计决策（已写 KDoc）：

- EmptyState / ErrorState 的图标默认装饰性（`contentDescription = null`），语义由标题+说明承担，避免读屏重复；
- ConfirmDialog 的 `destructive` 只切换确认按钮语气，不改变 M3 外部点击关闭行为；**危险操作必须在 title/message 写清对象、影响范围与可恢复性**（spec 10.4）；
- StarRating 用「实心/空心轮廓 + 数字文本 + 口径标签」三重表达，不允许只靠颜色区分口径；
- StatusChip 必须带文字，颜色只是辅助，不允许仅用颜色区分状态。

---

## 3. 文件结构

```text
app/src/main/java/com/cocwar/next/core/ui/
├── theme/
│   ├── Color.kt        # 唯一十六进制色值来源；ColorScheme + CocWarColors + CompositionLocal
│   ├── Type.kt         # Typography + CocWarNumericStyles（tnum 等宽数字）
│   ├── Shape.kt        # CocWarShapeTokens（6/8/10/12/16/24）+ M3 Shapes
│   ├── Dimens.kt       # CocWarSpacing / CocWarSizes / pageHorizontalPadding
│   └── Theme.kt        # CocWarToolTheme(themeMode|darkTheme) + CocWarPreviewTheme
├── components/
│   ├── AppTopBar.kt  PrimaryButton.kt  SecondaryButton.kt
│   ├── StatusChip.kt SectionHeader.kt  StatItem.kt  StarRating.kt
│   └── EmptyState.kt LoadingState.kt   ErrorState.kt ConfirmDialog.kt
└── preview/
    ├── PrimitiveComponentPreviews.kt   # 11 个 @Preview：TopBar/按钮/Chip/SectionHeader（浅+深）
    ├── DataStatePreviews.kt            # 18 个 @Preview：StatItem/StarRating/状态组件/ConfirmDialog（浅+深）
    └── ComponentGalleryPreviews.kt     # 5 个 Gallery Preview：浅/深 411dp + 320/411/800dp

app/src/debug/                          # 仅 debug 构建，不进入 release
├── AndroidManifest.xml                # 注册画廊 Activity（debug overlay）
└── java/com/cocwar/next/debug/DesignSystemGalleryActivity.kt
```

- Preview 共 **33** 个：Primitive 11、Data/State 18、Gallery 5；均使用 `CocWarPreviewTheme` 真实主题。
- **后续扩展（M2）**：`MonthPickerDialog`（列表与统计共用的月份选择器，空月份可选、1–12 网格）加入 `core/ui/components/`，并有浅/深 Preview（`MonthPickerPreviews.kt`）。
- Gallery Preview 覆盖 320dp（小屏）/ 411dp（普通）/ 800dp（大屏），内容纵向滚动、不横向溢出。
- Debug Gallery（真机自检入口）：`adb shell am start -n com.cocwar.next/com.cocwar.next.debug.DesignSystemGalleryActivity`，可切换浅/深色、打开 ConfirmDialog；默认浅色启动。

---

## 4. Design Tokens

### 4.1 颜色（`Color.kt`）

浅色（Paper）：

| Token | 值 | 用途 |
|---|---|---|
| background | `#F7F6F1` | 页面背景 |
| surface | `#FFFFFF` | 主要内容表面 |
| surfaceSecondary / surfaceVariant | `#F0EFE8` | 次级背景 |
| primary | `#315C49` | 主操作/选中 |
| primaryContainer | `#E3ECE5` | 主色浅容器 |
| primaryDark | `#234536` | 强调 |
| textPrimary / onSurface | `#252A26` | 正文 |
| textSecondary / onSurfaceVariant | **`#66705F`** | 次要文字（见 §7 偏差说明） |
| textTertiary | `#9A9E96` | 辅助说明 |
| border / outline | `#E7E6DE` | 描边/分割线 |
| success / warning / error / info | `#43845D` / `#B77A32` / `#B94B45` / `#527C9A` | 语义状态 |
| star / starEmpty | `#B08239` / `#CFCBBE` | 星数（spec 5.3 要求统一星色，原色表未给，新增 Token） |

深色（低饱和深灰绿）：background `#171C19`、surface `#202722`、surfaceSecondary `#29332C`、primary `#91B59C`、primaryContainer `#304638`、textPrimary `#E8EDE8`、textSecondary `#A6B0A7`、textTertiary `#7C887E`、border `#354039`、success `#82B88F`、warning `#D6A565`、error `#E28A82`、info `#8EADC4`、star `#D8B273`、starEmpty `#4A554D`。

- 扩展语义槽：`CocWarColors`（success/warning/info + 各自 container/onContainer、border、text*、star 等），经 `LocalCocWarColors` 提供；组件不直接写死。
- 所有状态同时有文字 + 图标/形状，不依赖颜色单独表达（spec 2.2 规则 7）。

### 4.2 Typography（`Type.kt`）

Display 32 Bold / Headline Large 26 SemiBold / Headline Medium 22 SemiBold / Title Large 18 SemiBold / Title Medium 16 SemiBold / Body Large 16 Normal / Body Medium 14 Normal / Body Small 12 Normal / Label Large 14 Medium / Label Medium 12 Medium / Label Small 11 Medium；行高按中文可读性统一设定。

数字使用 `CocWarNumericStyles`（`fontFeatureSettings = "tnum"`）：display/headline/title/body/label 五档，保证星数、次数、百分比对齐。

### 4.3 Shapes / Spacing / Sizes

- 形状：tag 6dp、button 8dp、input 10dp、card 12dp、cardEmphasis 16dp、bottomSheet 24dp、circle 50%。
- 间距：4/8/12/16/20/24/32/40dp；页面左右边距 `pageHorizontalPadding(screenWidthDp)` = <600dp→16、≥600dp→20、≥840dp→24。
- 尺寸：最小触控 48dp、按钮高 48dp、TopBar 56dp、图标 16/20/24、星标 18dp、状态图标容器 56dp、chip 高 26dp、进度 18dp/2dp、描边 1dp。

---

## 5. 预览与响应式检查

- 33 个 `@Preview` 全部编译通过，覆盖每个组件的浅色 + 深色，并包含禁用/加载/空/错误/破坏性等边界状态。
- Gallery Preview：浅/深 411dp + 320/411/800dp 三宽度；组件在窄屏不横向溢出（内容纵向滚动），大屏不被强制拉伸。
- 真机画廊（debug-only，vivo V2270A / Android 15）：浅色、深色、下半部分（Loading/Empty/Error）、ConfirmDialog 四张截图：`（截图已移除）`、`ui-ds-gallery-dark.png`、`ui-ds-gallery-dark-lower.png`、`ui-ds-confirm-dialog.png`；另外 `ui-ds-existing-home.png` 验证既有首页自动继承新主题。
- Robolectric 自动化：在 320/411/800dp 三种宽度下真实渲染组件并断言关键文案/语义，浅色+深色各跑一遍。

---

## 6. 测试与验收

| 项 | 结果 |
|---|---|
| 全量单测 | **555 tests / 0 failures / 0 skipped**（当时全量；当前 1376；原有 521 + Design System 34） |
| Design System 测试 | 34：`DesignSystemComponentsTest` 11、`DesignSystemInteractionTest` 9、`DesignTokenTest` 14 |
| 编译 | `:app:assembleDebug`、`:app:compileDebugKotlin` BUILD SUCCESSFUL |
| APK | `app/build/outputs/apk/debug/app-debug.apk`（0.3.0 为历史快照，当前 0.12.0-beta.1；debug 画廊不影响 release） |
| 既有业务回归 | 导入/列表/详情/备份全部测试保持绿色；业务页面文件未修改 |
| 主题兼容 | `MainActivity` 仍调用 `CocWarToolTheme(themeMode = ...)`，签名未变 |
| 无障碍 | 图标 `contentDescription`（返回/Chip 图标装饰性/状态文案）；触控 ≥48dp；状态双通道表达；字体使用 sp 跟随系统缩放 |
| 对比度 | 自写 WCAG 断言：浅/深正文 `onSurface/background` ≥4.5、`onSurfaceVariant/surface` ≥4.5、`onPrimary/primary` ≥4.5、`textSecondary/surfaceSecondary` ≥4.5（浅色实测 4.50，容差 4.49）、success/error 容器对 ≥3.0（实测 8.2–10.3） |

---

## 7. 与 UI-DESIGN-SPEC 的偏差 / 补充（需确认）

1. **浅色 Text Secondary 色值调整**：spec 原值 `#737970` 对白色 4.47、对 `#F0EFE8` 3.88，低于 WCAG AA 4.5；已按最小改动调为 **`#66705F`**（对白 5.19、对 surfaceSecondary 4.50）。深色未变。建议把 spec 2.2 表同步为 `#66705F`（本仓库未直接改 spec 文档）。
2. **新增 star / starEmpty Token**：spec 5.3 要求统一星色但色表未给值；采用低饱和金褐 `#B08239`（浅）/`#D8B273`（深），避免刺眼高亮金。
3. **新增状态容器色 Token**：spec 只给 success/warning/error/info 主色，Chip/ErrorState 需要浅容器 + 内容色；按主色派生 `successContainer/onSuccessContainer` 等 Token，全部集中在 `Color.kt`。
4. **组件范围**：本次实现任务要求的 11 个组件；spec 第 8 节建议的 AppBottomBar / StatCard / MemberListItem / WarListItem / AppBottomSheet / SearchBar 未实现（当前无业务页面使用；待对应页面开发时按 spec 增补，不预造）。
5. **多主题（5 套风格 × 明暗）**未实现：属 PRD FR-10.1 / M6，本次只落地 paper 单风格浅/深；主题入口已按 `ThemeMode` 预留。
6. **既有业务页面未迁移到新组件**：本次要求不开发业务页面；它们只通过 MaterialTheme 自动继承新色板/Typography/Shapes，未改布局。后续页面必须优先使用本设计系统组件。
7. **Tabular Figures 依赖系统字体支持**：`tnum` 已应用到数字 Token；若个别 ROM 字体不支持该 OpenType 特性，仍由布局保证对齐，视觉回退不影响数据正确性。
8. **Debug Gallery 为新增调试入口**（`app/src/debug/`）：仅 debug 构建，release 不包含；用于真机视觉自检，不属于业务页面。

---

## 8. 后续页面使用指南（必须遵守）

1. 新页面先读 `docs/UI-DESIGN-SPEC.md` + 本报告；颜色只从 `MaterialTheme.colorScheme` / `LocalCocWarColors` 取，尺寸只从 `LocalSpacing` / `LocalCocWarSizes` / `LocalCocWarShapes` 取。
2. 优先复用 11 个公共组件；需要新组件时先判断是否 2 个以上页面复用，再放入 `core/ui/components/` 并补浅/深 Preview + 测试。
3. 数字一律用 `CocWarNumericStyles`；星数一律用 `StarRating` 并标注口径（有效贡献/原始攻击星数）。
4. 每个页面必须同时自检浅色/深色；空/加载/错误状态使用 `EmptyState`/`LoadingState`/`ErrorState`；危险操作使用 `ConfirmDialog` 并写清影响面。
5. 页面左右边距用 `pageHorizontalPadding(screenWidthDp)`；布局需适配 320dp 小屏不横向溢出。
6. 禁止：页面内十六进制色值、局部自定义字体/圆角、重复实现按钮/标签/状态组件、只靠颜色表达状态。
7. 合并前运行：`scripts/gradlew.sh :app:assembleDebug :app:testDebugUnitTest --max-workers=1`，并附浅/深截图或 Compose Preview。

---

## 6. 2026-11-05 全项目 UI 规范审计与整改

审计发现：Design System 组件本身合规，但 **feature 业务层存在绕过 Token 的实现**，原验收报告第 8 行未写明适用范围，容易被读成「全项目合规」。已整改：

| 问题 | 整改前 | 整改后 |
|---|---|---|
| 硬编码圆角 `RoundedCornerShape(N.dp)` | 13 处（backup / imports） | **0 处** |
| 裸 `TopAppBar`（绕过 AppTopBar） | 6 个页面 | **0 处**，全部复用 `AppTopBar`（新增 `backEnabled` 参数支持保存中禁用返回） |
| 硬编码字号 / 颜色 | 0 | 0 |
| 硬编码中文文案 | 0 | 0 |
| 固定页面边距（24dp / 16dp） | Home/Settings 固定 24dp | 全部改用 `pageHorizontalPadding()`（手机 16dp、≥600dp 20dp、≥840dp 24dp） |
| 星数组件未在业务使用 | 0 处使用，全部纯文本 | 详情页、导入预览改用 `StarRating`（扩展 `maxStars` 至 6，新增 `starSizeCompact`） |
| 数字未用等宽样式 | 多处 | 排名/星数/统计数字改用 `CocWarNumericStyles` |
| Home 自绘 Loading/Empty | 私有实现 | 改公共 `LoadingState` / `EmptyState`，按钮改 `PrimaryButton` / `SecondaryButton` |
| 无静态守卫 | — | 新增 `DesignTokenGuardTest`（5 条规则：圆角/字号/颜色/裸 TopAppBar/中文硬编码），每次 `testDebugUnitTest` 生效 |

保留的 dp 字面量：37 处**确无 Token 对应**的尺寸（6.dp 间距、10.dp 间距/内边距、14.dp、36.dp、84.dp、160.dp、280.dp、320.dp、360.dp、420.dp、6.dp 阴影等），未强行造 Token。

补充测试：`IdentityContentTest` 5 例（加载/失败/内容/深色/320dp），补齐 identity 唯一缺失的 Compose 渲染覆盖。

全量：**1241 tests / 0 失败 / 0 跳过**（当时全量；当前 1376）。

---

## 7. 2026-11-05 规范差距补齐（底部导航 / OCR 原图对照）

审计中「未按规范实现」的两项功能级差距已补：

| 规范条目 | 整改前 | 整改后 |
|---|---|---|
| 6.1 底部导航（首页/战争/成员/更多） | 无底部导航，靠首页按钮跳转 | 新增 `AppBottomBar`（`core/ui/components`）；四个一级页面共用 `Scaffold` 底部栏，非一级页面自动隐藏；切换用 `popUpTo+saveState/restoreState`，重复点当前 tab 不重复入栈 |
| 7.7 OCR 校验页原图对照 | 只有 CSV 文本预览 | 新增 `SourceImageStrip` + `SourceImageViewer`：云端通道把已选截图带入预览页，缩略图点击看全屏原图（上一张/下一张）；「看不清（-1）」既有的黄色提示与行内「看不清」文案保留 |

配套调整：
- 一级页面（战争/成员/更多）不再显示返回箭头（`onNavigateBack` 改为可空），由底部导航承担切换；
- 首页去掉与底部导航重复的「战报列表」「花名册」按钮，保留「导入战报」（规范要求显眼入口）+「统计」；
- 新增 `AppBottomBarTest` 6 例（四项文案/点击回调/当前项不重复/深色/320dp），`ImportSourceImagesTest` 4 例（空列表不渲染/标题计数/点击索引/320dp）。

**未采纳项（有意跳过）**：规范 7.1 的「未出刀/未参战提醒」不做 —— 数据来自战报截图，导入时该场战斗已结束，"还没出刀"在录入后没有行动意义，保留会造成误导。

全量：**1250 tests / 0 失败 / 0 跳过**（当时全量；当前 1376）；版本 0.8.0（历史快照）。

### 7.1 真机验证（2026-11-05，vivo V2270A / Android 15，v0.8.0）

| 项 | 结果 |
|---|---|
| 四个 tab 切换 | ✅ 首页/战争/成员/更多 均正常，选中指示器随之移动 |
| 一级页面无返回箭头 | ✅ |
| 二级页面隐藏底栏 | ✅ 设置 →「数据管理」无底栏、有返回箭头，返回后回到「更多」并恢复底栏 |
| 深色主题 | ✅ 底栏底色/图标/文字随主题切换，无紫色外溢 |
| OCR 原图对照 | ✅ 2 张截图 → 识别 → 预览页顶部「原图对照（2 张）」缩略图 → 点开全屏「第 1 / 2 张」→「下一张」切到「第 2 / 2 张」→ 关闭回预览 |
| 成员表星数 | ✅ 6 分制正确：6 星全实心、4 星 2 个空心，颜色为哑光青铜 `#B08239`（非刺眼亮金） |

**真机发现并修复的 2 个缺陷**（均已补测试）：

1. **底栏是 M3 默认紫色**：`ColorScheme` 未定义 `surfaceContainer*` 系列，`NavigationBar` 退回 Material 默认紫色，整块 UI 跑出规范色板 → 在 `Color.kt` 明确定义 Light/Dark 两套容器色；
2. **原图查看器「下一张」点不动**：`SourceImageViewer` 用普通局部变量存 `index`，非 Compose 状态不触发重组 → 改成 `mutableIntStateOf`，并加翻页回归测试。
