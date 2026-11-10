# UI 重构 v2.0 报告（中性白 · 大厂风）

**版本：** v2.0 · 2026-11-06
**范围：** 全站视觉基线、底部导航、卡片体系、token 与规范文档
**结论：** 从「绿色纸感手账」整体换向「中性白 + 墨黑 + 单一蓝」的大厂式视觉，编译通过、全量单测通过、token 守卫全绿。

---

## 0. 一句话

页面底换成 **微灰白 `#F2F3F5`**（不是纯白，避免大面积刺眼），内容承载换成 **纯白卡**，主操作换成 **墨黑**，全站只保留 **一个强调色（蓝 `#2563EB`）**；底部导航改成 **5 槽、中间是导入动作**；**卡片最多两层**，且所有文字/语义色按 WCAG 重新实算。

---

## 1. 为什么换

| 依据 | 结论 |
| --- | --- |
| 用户决策（2026-11-06） | 不再使用绿色手账本风格；主色调用最常见的白（非纯白）；底部导航 5 槽、中间导入；卡片最多两层 |
| 调研 `docs/research/mobile-ui/` | iPhone HIG / M3 token / 11 个极简 App 的手法：白卡贴灰底、单强调色、行 + 1px 线、层级靠字号字重而非色调叠层 |
| v1.0 实测缺陷 | `textTertiary 2.52:1`、白卡与页面底面差 `1.065:1`（分组实际不可见）、动效/触感为 0 |

---

## 2. 设计基线对照

| 维度 | v1.0（绿色纸感） | v2.0（中性白） |
| --- | --- | --- |
| 页面底 | `#F7F6F1` 米白 | `#F2F3F5` 微灰白（与白卡面差 1.11:1） |
| 内容卡 | `#FFFFFF` / `#F0EFE8` 混用 | `#FFFFFF` 纯白，仅此一档 |
| 主色 | `#315C49` 墨绿 | `#0F1419` 墨黑（深色反相为 `#E7E9EA`） |
| 强调色 | 绿色主色兼任 | `#2563EB` 蓝，**唯一**强调色（选中/链接/进度/焦点） |
| 语义色 | 与绿主色同调、偏灰绿 | 独立中性语义色（success `#067647` / warning `#B54708` / error `#B42318` / info `#175CD3`） |
| 圆角 | 卡片 12/16、按钮 8 | 卡片 16、重点卡 20、浮层 28、**按钮与标签 = 胶囊** |
| 卡片层级 | 允许嵌套（实测有卡内卡） | **最多两层**：`SectionCard` → `InsetContainer` |
| 底部导航 | 4 槽（首页/战争/成员/更多） | **5 槽**（首页/战报/**导入**/成员/更多），中心为动作按钮 |
| 字距 | 全站 0 | 随字号变化（display -0.6sp … label +0.2sp） |

---

## 3. Token 层

改动文件：`core/ui/theme/{Color,Type,Shape,Dimens}.kt`。

### 3.1 颜色

浅色：`background #F2F3F5` / `surface #FFFFFF` / `surfaceSecondary #EDEFF2` /
`primary #0F1419` / `accent #2563EB` / `text 0F1419·536471·5F6D7E` / `border #E4E7EC` /
`star #C27B0F`。

深色：`background #0C0E11` / `surface #171A1F` / `surfaceSecondary #1F2429` /
`surfaceElevated #1B1F25` / `primary #E7E9EA`（反相）/ `accent #60A5FA` /
`text E7E9EA·9BA1A6·8B949E` / `border #2A2F37`。

新增扩展槽：`CocWarColors.accent`、`accentContainer`、`onAccentContainer`、`surfaceElevated`。

### 3.2 对比度实算（全部通过）

| 色对 | 浅色 | 深色 |
| --- | --- | --- |
| 正文 / 页面底 | 16.97 | 15.87 |
| 次要文字 / 页面底 | 5.61 | 7.40 |
| 第三档灰 / 页面底 | 4.76 | 6.28 |
| 第三档灰 / 卡片 / 内嵌容器 | 5.28 / 4.59 | 5.67 / 5.09 |
| 白卡 / 页面底（面差） | 1.11 | 1.11 |
| 强调色 / 卡片 | 5.17 | 6.86 |
| 星数（图形）/ 卡片 | 3.42 | 9.85 |

> `DesignTokenTest` 从 14 条断言扩到 **21 条**，新增：第三档灰三底、强调色两主题、星数图形 3:1、白卡面差 ≥1.10、内嵌容器面差 ≥1.03。

### 3.3 圆角 / 字距 / 尺寸

- `Shape.kt`：`tag` / `button` = 胶囊，`input` 12、`inset` 12、`card` 16、`cardEmphasis` 20、`bottomSheet` 28；`MaterialTheme.shapes` 映射修正（`extraSmall` 给输入框，`small` 给 Chip）。
- `Type.kt`：新增 `letterSpacing`（display -0.6 / headlineLarge -0.4 / headlineMedium -0.3 / titleLarge -0.16 / 小字号 +0.1~0.2）。
- `Dimens.kt`：新增 `bottomBarHeight 60`、`centerActionSize 44`、`navIconSize 22`、`rowSingleLine 56`、`rowTwoLine 72`。

---

## 4. 组件层

### 4.1 新增三个公共组件（`core/ui/components/SectionCard.kt`）

| 组件 | 职责 |
| --- | --- |
| `SectionCard` | **唯一合法的页面级白卡**：16dp 圆角 + 1px `outlineVariant` 描边 + 16dp 内边距 + 零阴影，可带卡内标题与右侧操作 |
| `InsetContainer` | 卡内**第二层**分组：`surfaceSecondary` 填充 + 12dp 圆角，不描边 |
| `SectionDivider` | 卡内 1px 行分隔线 |

配套：浅/深/320dp 三张 Preview（`core/ui/preview/SectionCardPreviews.kt`）+ `SectionCardTest`（5 条）。

### 4.2 底部导航 5 槽（`AppBottomBar`）

- 顺序：首页 / 战报 / **导入（中心动作）** / 成员 / 更多；枚举仍只有 4 个 tab，导入不进枚举。
- 容器：`surface` 底 + 顶部 1px 线 + 内容高 60dp + `navigationBarsPadding()`（padding 在 Surface 内部，白底铺到手势区）。
- 普通项：22dp 图标 + 11sp 标签，选中 = `onSurface` + SemiBold，未选 = `textTertiary`，`selectable(Role.Tab)` 且点当前项不重复回调。
- 中心：44dp 圆形 `primary` 底 + 反色加号 + 11sp「导入」，整块触控 60dp × 1/5 宽，只回调 `onImport`、不参与选中态。
- 测试：`AppBottomBarTest` 7 条（含 320dp 像素边界不溢出、选中语义）。

### 4.3 「卡片最多两层」是怎么保证的

- 全项目 **裸 `Card(` = 0**（重构前 31 处 `Card(`/伪卡片分散在 16 个文件）。
- `SectionCard` 调用 = 页面级白卡；卡内第二层只剩 `InsetContainer` / `SectionDivider`（实测仅 3 处 inset 容器：成员进攻槽 + 待确认横幅 ×2）。
- 逐行卡片全部拆除：统计「逐场卡 / 成员卡 / 预警卡」、备份冲突行、导入行、花名册行、身份行 → 「无卡行 + 1px 分隔线」。

---

## 5. 逐页改造

| 页面 | 关键变化 |
| --- | --- |
| 首页 | 品牌头（无卡）+ 主状态卡（焦点数字 `display`）+ 快捷入口卡 + 无卡列表；无 Banner、无 KPI 平铺 |
| 战报列表 | 无卡行 + 末行不画线，72dp 行高，右列等宽星数 End 对齐；筛选改 `FilterChip` 胶囊 |
| 战报详情 | 头部卡焦点 = 总星数（26sp）+ **口径标注「有效贡献」**；统计卡 5 行×2 组；成员表 = 一张白卡 + 列头 + 无卡行 + 内嵌进攻槽 |
| 统计三视图 | Hero 白卡（场数 emphasis + 进攻率环）+ 逐场/成员/预警三块「`SectionHeader` + 白卡 + 分隔线」；数字统一等宽右对齐 |
| 联赛赛季 | Hero 环中心百分比为唯一焦点；场次/成员两区块白卡；**满场胶囊中性化**（去掉满屏绿） |
| 花名册 | `SectionHeader` + 一张白卡 + 72dp 行 + 内缩分隔线 + 行尾 chevron |
| 导入（四步） | 新增步骤条（24dp 数字圆点 + 标签 + 连接线，当前步 accent）；输入区三张卡；预览行无卡化；失败卡 = 白卡 + `errorContainer` 头部 |
| 数据管理/备份 | 步骤条（导入四步 / 导出两步）；概览 5 张卡；冲突行改「本机/备份摘要 + 右开关」；提示条改 `StatusChip` 而非整卡染色 |
| 云端 OCR 设置 | 分组白卡 + 32dp 图标容器 + 56/72dp 行；表单标签在上、错误贴字段；开关/焦点/进度统一 `accent`；编辑页底部固定操作条 |
| 身份管理 | 四个 tab 全改无卡行；批量操作收敛为底部一条 `PrimaryButton`；改名/合并进溢出菜单 |
| 截图图库 | `LazyVerticalGrid`（2/3/4 列，`x2` 间距，`inset` 圆角），**不给每张图套白卡**；全屏查看沿用 `AppTopBar` |
| 使用说明 | 每节一张白卡 + 序号步骤行；已知局限用 warning 色 inset 容器 |
| 设置（更多） | iOS 式 5 个分组卡：56/72dp 行、32dp 图标容器、行间 1px 线、行尾 chevron / RadioButton |

---

## 6. 验证

| 项 | 结果 |
| --- | --- |
| `:app:compileDebugKotlin` | ✅ 通过（仅既有 deprecation 警告） |
| `:app:testDebugUnitTest` | ✅ 全量通过（详见测试报告） |
| `:app:assembleDebug` | ✅ 通过 |
| `DesignTokenGuardTest` | 5/5（无 `RoundedCornerShape(N.dp)` / `fontSize` / `Color(0x…)` / 裸 `TopAppBar` / 硬编码中文） |
| `DesignTokenTest` | 21/21（含新增 7 条对比度/面差断言） |
| 单文件行数 | feature 下最大 400 行（`ImportViewModel`），屏幕文件 ≤ 400；无超限 |
| 裸 `Card(` | 0 |
| 新增/修改文件 | 63 改 + 14 新增（其中 4 个新增为拆文件，避免超 400 行） |

### 6.1 设备验证（MuMu 模拟器 · Android 15 / API 35 · 720×1280@320dpi ≈ 360dp）

| 场景 | 结果 | 证据 |
| --- | --- | --- |
| 首页 / 战报列表 / 详情 / 统计 / 设置 · 浅色 | ✅ | `docs/screenshots/ui-v2-{home,list,detail,stats,settings}-light.png` |
| 设置 · 深色 | ✅ | `docs/screenshots/ui-v2-settings-dark.png` |
| 320dp 宽（`wm size 640x1280`） | ✅ 首页与列表均无横向溢出，5 槽导航完整 | 已实测 |
| 导入四步（真实 CSV） | ✅ 步骤条、预览、固定动作区均正常，成功导入 11 人 | 已实测 |

**设备上发现并修复的两个问题**（Robolectric 无法暴露）：

1. **底部导航中心标签被裁切**：原 60dp 内容区 + 「垂直居中」时，44dp 圆 + 15dp 标签 = 59dp 几乎占满，标签下沿超出边界被系统裁掉。改为 **72dp 内容区 + 全部底部对齐 + 8dp 底部留白**，五个标签共享基线、中心按钮自然抬起（抖音式）。
2. **详情页把 7 位标准战报名当主标题**：`0261101` 显示为卡片里最大的字。按 PRD FR-2.1 改为 **主标题显示「第 N 场」**，原始编码降为等宽脚注（保留可追溯性、可点击改名）。

**误报排除**：花名册/导入预览里「龘城」出现字形叠印，是 MuMu 系统字体缺「龘」(U+9F98) 的 fallback 叠字，DB 里名称是干净的 `龘城`，真机不会出现。

### 6.2 第二轮设备复核（用户三条决定，同日完成）

| # | 决定 | 实现 | 设备验证 |
| --- | --- | --- | --- |
| 1 | 删除收进左滑 | 战报列表 / 花名册行内**不再常驻垃圾桶**，改 `SwipeToDismissBox` 的 EndToStart；滑过阈值弹确认框并自动复位。**保留可见入口**：战报详情页顶栏红色删除图标、成员详情弹层红色「移出花名册」 | 列表/花名册左滑均弹出正确确认框；详情页与成员详情入口均可见 ✅ |
| 2 | 统计两层 Tab 可改 | 三行页头改两行：类型胶囊 + 月份胶囊（第 1 行），三视图 `SingleChoiceSegmentedButtonRow`（第 2 行） | 页头明显变轻，分段控件选中态正常 ✅ |
| 3 | 中心标签可降灰 | 「导入」标签从 `primary` 改 `textTertiary`，圆形按钮仍是唯一最高对比 | 五个标签齐平、不再出现「两个黑点」 ✅ |

新增截图：`ui-v2-list-swipe.png`（无垃圾桶的干净列表）、`ui-v2-stats-segmented.png`（两行筛选）、`ui-v2-roster-detail.png`（成员详情里的移出入口）、`ui-v2-detail-delete-entry.png`（详情页顶栏删除）。

**红线保持**：手势不是唯一入口——详情页顶栏与成员详情弹层是左滑之外的可见替代路径，且删除/移出都仍走 `ConfirmDialog` + 撤销。

---

## 7. 规范与文档同步

- `docs/UI-DESIGN-SPEC.md` → **v2.0**：色彩系统、风格关键词、字距、圆角、卡片（最多两层）、5 槽导航、组件清单、禁止项、验收标准、深色层级规则、首页骨架。
- `AGENTS.md` / `CLAUDE.md`：设计基线改为 v2.0，补「卡片最多两层 / 5 槽导航 / 主色墨黑 + 唯一强调色」铁律，组件清单更新。
- `docs/research/mobile-ui/`：本轮改造的调研与实算依据（HIG / M3 / 11 个极简 App）。

---

## 8. 遗留与建议

| # | 事项 | 建议 |
| --- | --- | --- |
| 1 | 首页没有「最近战报」列表 | `HomeViewModel` 只暴露三个计数，需扩 `observeRecentEvents` + `HomeUiState` 字段（跨层改动，未擅自做） |
| 2 | 步骤条有两份私有实现（imports / backup） | 可收敛为 `core/ui/components/StepTrail.kt`，补 Preview + 测试 |
| 3 | 设置型行有三份私有实现（cloudsettings / identity / guide） | 可收敛为 `core/ui/components/SettingsRow.kt` |
| 4 | ~~中心「导入」标签比普通 tab 标签低约 9dp~~ | **已在设备验证中修掉**：72dp 内容区 + 底部对齐 + 8dp 留白，五标签共享基线 |
| 5 | `StatsFilterBar` 仍是三行结构 | 可换成胶囊分段控件（需新组件 + 字符串） |
| 6 | 24 个未被引用的字符串键（含历史遗留） | 建议单独一批清理，避免与功能改动混在一起 |
| 7 | ~~真机目视~~ | **已用 MuMu 模拟器完成**（浅/深 / 320dp / 真实 CSV 导入）；真机（vivo V2270A）待重连后建议再扫一遍字体与性能 |
| 8 | 顶栏高度 | 已删掉零引用的 `CocWarSizes.topBarHeight = 56dp`（真实渲染为 M3 的 64dp）；若将来要压到 56dp，应走 `TopAppBar` 的 token 而不是外层 `height()`，否则会与状态栏 insets 打架 |

---

## 9. 回归方式

```bash
scripts/gradlew.sh :app:assembleDebug        # 构建
scripts/gradlew.sh :app:testDebugUnitTest    # 全量单测（含 token 守卫与对比度断言）
```

关键回归锁：

- `core/ui/DesignTokenGuardTest`：feature 层不得硬编码色/字号/圆角/自绘顶栏/中文文案。
- `core/ui/theme/DesignTokenTest`：对比度与面差门槛。
- `core/ui/components/AppBottomBarTest`：5 槽与中心导入。
- `core/ui/components/SectionCardTest`：白卡与卡内嵌容器。
