# 01 · Apple HIG 与 iPhone 设计特点

> 核查时间：**2026-11-06**（在线抓取 developer.apple.com 的 HIG 官方 JSON 源 + UIKit 文档页逐条核对，非凭记忆）。
> 证据分级：**A** = Apple 官方页面原文（HIG / UIKit 文档 / Developer News）；**C** = 第三方转述或社区实测（正文标注「待核实」）。WWDC 会话只作扩展阅读列在第 11 节，未作为数值依据。
> 取舍原则：只写「能落到 Compose 上」的结论，夸 iPhone 的部分一律省略。

---

## 0. 版本背景先对齐（不核对版本就写设计规范 = 写错）

| 项目 | 2026-11 的实际状态 | 证据 |
| --- | --- | --- |
| 在售 iOS | **iOS 27**；27.2 于 2026-10-26 发布，27.3 beta 于 2026-11-03 开放 | [Apple Developer News](https://developer.apple.com/news/?id=6gpufove)（A）+ [MacRumors 27.2 发布](https://www.macrumors.com/2026/10/26/apple-releases-ios-27-2/)（C） |
| iOS 27 正式版 | 2026-09-14（与 iPadOS/macOS/watchOS 27 同日） | [MacRumors 2026-09-09](https://www.macrumors.com/2026/09/09/apple-announces-ios-27-release-date/)（C） |
| 设计语言 | Liquid Glass 自 iOS 26（2025）引入；iOS 27 做「深度 / 可读性」修订，并加入全局透明度滑杆 | [HIG · Materials](https://developer.apple.com/design/human-interface-guidelines/materials)（A）+ [TOI 2026-06-08](https://timesofindia.indiatimes.com/technology/tech-news/apple-gives-liquid-glass-a-do-over-at-wwdc-2026-adds-a-transparency-slider-in-ios-27-and-macos-golden-gate/articleshowprint/131593381.cms)（C） |
| SF Symbols | 2026 年版（下载包 `SF-Symbols-27.dmg`），**7,000+ 符号、9 权重、3 尺度** | [SF Symbols](https://developer.apple.com/sf-symbols/)（A） |
| 新机型 | **iPhone Duo**（折叠，内外双屏）已有独立 HIG 章节，HIG 首次出现「预留区域 reserved regions」概念 | [HIG · Designing for iPhone Duo](https://developer.apple.com/design/human-interface-guidelines/designing-for-iphone-duo)（A） |

关键提醒：HIG 的 **Materials 页** Liquid Glass 章节自 **2025-09-09** 后未再改写（见该页 changelog），但系统行为在 iOS 27 变了（透明度滑杆）。**引用 HIG 原文≠引用当前系统行为**，凡是「材质、透明度」相关内容都必须真机核对，不要抄 2025 年的二手博客。

---

## 1. HIG 的结构与「iPhone 为什么看起来轻、直接、内容前置」

### 1.1 HIG 的结构（决定你该去哪个页面查）

HIG 不是一本平铺的书，是 **5 层 + 平台篇**：

- **Foundations**：Accessibility / App icons / Color / Layout / Materials / Motion / Typography / SF Symbols / Dark Mode（逐页可查，如 [Color](https://developer.apple.com/design/human-interface-guidelines/color)、[Layout](https://developer.apple.com/design/human-interface-guidelines/layout)）
- **Patterns**：Modality / Loading / Undo and redo / Searching / Drag and drop —— 跨组件的**流程级**规范
- **Components**：Bars（[tab bars](https://developer.apple.com/design/human-interface-guidelines/tab-bars) / [toolbars](https://developer.apple.com/design/human-interface-guidelines/toolbars)）、Views（[sheets](https://developer.apple.com/design/human-interface-guidelines/sheets) / [alerts](https://developer.apple.com/design/human-interface-guidelines/alerts) / [action sheets](https://developer.apple.com/design/human-interface-guidelines/action-sheets) / [lists and tables](https://developer.apple.com/design/human-interface-guidelines/lists-and-tables) / [scroll views](https://developer.apple.com/design/human-interface-guidelines/scroll-views)）、Controls（[buttons](https://developer.apple.com/design/human-interface-guidelines/buttons)）、Menus（[context menus](https://developer.apple.com/design/human-interface-guidelines/context-menus)）、Text
- **Inputs**：Gestures / Keyboards / Pointing devices / 语音；**Technologies**：Siri / Pencil / Widgets
- **平台篇**：designing-for-ios / designing-for-iphone-duo / designing-for-macos

工程含义：**规范要按「Foundations 出 token、Components 出组件、Patterns 出流程」三层拆**，不要把 alert 的规则写进 Color 章节。这条直接对应本仓库 `UI-DESIGN-SPEC.md` 的 2/3/4 章（Foundations）与第 8 章（Components）的现有分工——结构是对的，缺的是 Patterns 层（状态流转、撤销、错误分级）。

### 1.2 官方设计原则只有 8 条

Purpose / Agency / Responsibility / Familiarity / Flexibility / Simplicity / Craft / Delight —— [HIG · Design principles](https://developer.apple.com/design/human-interface-guidelines/design-principles)（A）。

其中真正解释「轻」的是 Agency 条目下的原文：**"Stay out of the way. ... The best designs are unobtrusive and present when people need them."** 以及 **"Help people recover from mistakes"**（可撤销 → 少确认框）。

### 1.3 「轻、直接、内容前置」的 4 个机制（都能验证，不是感觉）

1. **功能层与内容层分离**。HIG 明确要求控件用 Liquid Glass 浮在内容之上，**并禁止把 Liquid Glass 用在内容层**：`Don't use Liquid Glass in the content layer`（[Materials](https://developer.apple.com/design/human-interface-guidelines/materials)，A）。所以 iPhone 的「轻」不是少画东西，而是**控件自带一层材质，不需要卡片/边框去框内容**。
2. **内容优先占满屏、控件半透明覆在上面**。同页：`For full-screen background content, be sure to extend it underneath sidebars, toolbars, and tab bars`（[Layout](https://developer.apple.com/design/human-interface-guidelines/layout)，A）。
3. **标题让位给内容**。iOS 的 large title 会随滚动收缩成标准标题，滚回顶部再展开（[Toolbars · iOS](https://developer.apple.com/design/human-interface-guidelines/toolbars)，A），首屏信息量交给内容而不是导航。
4. **直接操纵 + 惯性**。手势响应要求 `as responsively as possible`，且自定义手势只能补充、不能替代标准手势（[Gestures](https://developer.apple.com/design/human-interface-guidelines/gestures)，A）。

反过来：**iPhone 的「轻」是省掉了容器，不是省掉了信息**。数据密集型工具照搬「去掉卡片」会直接变成一坨裸文本——这是本项目最容易踩的坑（详见第 9 节）。

---

## 2. 布局

### 2.1 safe area（安全区）

定义原文：safe area 是窗口中**不被硬件特征或其他视图（toolbar、tab bar、status bar）遮挡**的区域，遵守它是「essential」，尤其针对 **Dynamic Island**（[Layout · Guides and safe areas](https://developer.apple.com/design/human-interface-guidelines/layout)，A）。官方**不公布**具体 pt 常数，必须运行时读 API（SwiftUI `safeAreaInsets` / UIKit `safeAreaInset`）。

- 公开实测（C，待核实具体机型）：灵动岛机型顶部 ≈ 59–62pt，底部 home indicator ≈ 34pt，非灵动岛机型顶部 ≈ 44–48pt。**这些数字只能用来做设计稿参考，代码里一律读 insets。**
- iPhone Duo 新增「保留区域」：外屏前摄、内屏前摄（仅激活时存在）、折叠区（半折叠时把内屏切成两块可用区）（[Designing for iPhone Duo](https://developer.apple.com/design/human-interface-guidelines/designing-for-iphone-duo)，A）。

### 2.2 layout margins

HIG 只说「尊重系统定义的 margins 与 guides」，**不给数字**（同 2.1 出处）。数字来自 UIKit 行为：`systemMinimumLayoutMargins` 是系统对 root view 的最低边距要求，你设的更小会被系统抬上去（示例中系统最低 20pt / 你写 10pt → 实际用 20pt）（[systemMinimumLayoutMargins](https://developer.apple.com/documentation/uikit/uiviewcontroller/systemminimumlayoutmargins)，A）。

工程惯例值（C，非 HIG 明文，别当规范引用）：iPhone 竖屏 16pt、iPad/regular width 20pt。

> 本项目已有 `pageHorizontalPadding(screenWidthDp)`：`<600dp→16dp`、`>=600→20dp`、`>=840→24dp`。**与上面惯例值一致，无需改**。

### 2.3 触控目标：44×44 pt

| 场景 | 默认 | 最小 | 出处 |
| --- | --- | --- | --- |
| 控件尺寸（iOS/iPadOS） | **44×44 pt** | **28×28 pt** | [Accessibility · Mobility](https://developer.apple.com/design/human-interface-guidelines/accessibility)（A） |
| 按钮命中区域 | **≥44×44 pt**（visionOS 60×60） | — | [Buttons](https://developer.apple.com/design/human-interface-guidelines/buttons)（A） |

配套间距：带边框的控件四周约 **12pt**，无边框控件距可见边缘约 **24pt**（同 Accessibility 页，A）。

> 本项目 `CocWarSizes.minTouchTarget = 48dp`，**比 Apple 的 44 更严，保持不动**。真正的缺口在**视觉尺寸小于热区的组件**：`chipHeight = 26dp`、`starSizeCompact = 12dp`——它们是「视觉尺寸」，必须有独立的透明热区包裹，见第 10 节第 2 条。

### 2.4 小屏 / 大屏 / 横竖屏

- **用 size class 判断，不要用机型或横竖屏判断**：`Determine layout based on size classes, not device type or orientation`（[Layout · Size classes](https://developer.apple.com/design/human-interface-guidelines/layout)，A）。理由：横竖屏不告诉你可用空间有多少，size class 才告诉你。
- 尺寸变化只允许改**可见的功能量**，不允许改**功能本身**；强制锁定方向的 App 也必须保证布局可缩放（即「锁定竖屏」不能豁免适配）（同页）。
- 大屏差异的真实来源不是「Pro Max 更宽」，而是**控件形态会换**：iPadOS 的 tab bar 跑到顶部并可选转成侧边栏（[Tab bars · iPadOS](https://developer.apple.com/design/human-interface-guidelines/tab-bars)，A）。iPhone 上**不存在**这种切换。

### 2.5 键盘避让

HIG 只给方向（输入类型与键盘匹配，[Text fields](https://developer.apple.com/design/human-interface-guidelines/text-fields)，A），具体机制在 API：iOS 15+ 用 `keyboardLayoutGuide` 作为可参与 Auto Layout 的约束对象（[keyboardLayoutGuide](https://developer.apple.com/documentation/uikit/uiview/keyboardlayoutguide)，A）。

对 Compose 的等价物是 `WindowInsets.ime` + `Modifier.imePadding()`；关键不是「有没有加」，而是**加在正确层级**：加在滚动容器的 `contentPadding` 上会重复计算，加在 Scaffold 上才不叠加。

---

## 3. 导航

### 3.1 tab bar（iOS 26/27 的形态已经变了）

- **位置与材质**：iOS tab bar **浮在内容之上**，图标坐在 Liquid Glass 材质上，下方内容可以透出（[Tab bars · iOS](https://developer.apple.com/design/human-interface-guidelines/tab-bars)，A）。
- **数量上限**：现行 HIG **不再写死「最多 5 个」**。它写的是「用必要的数量」「避免溢出（overflow）」，因为空间不足时**最右一项会变成 More tab**，而 More 会让被隐藏内容难以被发现（同页，A）。唯一出现的数字是：允许自定义 tab 时，默认列表**建议 ≤5 项**（iPadOS 段，A）。
- **标签文案**：`Use single words whenever possible`（A），**无字符数上限**。真正有硬指标的是工具栏标题：**< 15 个字符**（[Toolbars · Titles](https://developer.apple.com/design/human-interface-guidelines/toolbars)，A）。
- **选中态**：`Prefer filled symbols or icons` —— iOS tab bar 偏好 **filled**，工具栏偏好 **outline**（[SF Symbols](https://developer.apple.com/design/human-interface-guidelines/sf-symbols)，A）。
- **不要隐藏/禁用 tab**：内容为空也要保留入口并解释原因（A）——这条对「统计三视图无数据」直接成立。badge 是红胶囊 + 白字数字/感叹号，只给关键信息（A）。

### 3.2 navigation bar：large title 还是 inline

- 默认行为：large title **随滚动收缩为标准标题**，滚回顶部恢复（[Toolbars · iOS](https://developer.apple.com/design/human-interface-guidelines/toolbars)，A）。
- 取舍准则（工程化翻译）：**一级页面 + 可滚长列表 → large title**（滚动后自动省空间，首屏强调"我在哪"）；**详情页 / 表单页 / 有分段控件的页 → inline**（标题区要留给控件）。
- 标题不超过 **15 字符**；**不要用 App 名做标题**；一个页面**只放一个主操作**，放在 trailing 侧并用 prominent 样式（同页，A）。

### 3.3 modal vs push

HIG 的判据是「**是否离开当前上下文**」：

- **push**：进入更深一层的**同一份内容**（列表 → 详情），有回退栈，可预测。
- **modal**：让人完成一件**独立的、范围明确的任务**；原文要求 `Aim to keep modal tasks simple, short, and streamlined`，且**禁止在 modal 里再讲一套层级**（`avoid creating a modal experience that feels like an app within your app`）（[Modality](https://developer.apple.com/design/human-interface-guidelines/modality)，A）。
- **一次只允许一个 modal**；要换内容先关掉前一个（同页，A）。
- modal 必须**始终有明确退出方式**（iOS：顶部按钮或下滑），有未保存内容时先确认（同页，A）。

### 3.4 sheet 与 detents（可停靠高度）

- 系统定义两个 detent：**large = 完全展开高度**；**medium ≈ 完全展开高度的一半**（`about half of the fully expanded height`）（[Sheets · iOS](https://developer.apple.com/design/human-interface-guidelines/sheets)，A）。
- 规则：加 medium 才能停在两档；**只给 medium 就永远展不到全高**（A）——这是筛选面板最实用的一档。必须**显示 grabber**（顶部小横条），它同时是 VoiceOver 的调整入口（A）。
- 支持**下滑关闭**；有未保存改动时，下滑前用 action sheet 确认（A）。按钮位置：单页 sheet 的 Cancel 在顶部 leading，Done 在 trailing；**不要同时出现 Cancel / Done / Back 三个**（A）。

### 3.5 context menu（长按）

- 入口：**触摸长按**（iOS/iPadOS）、`Control`+点击、触控板次要点击（[Context menus](https://developer.apple.com/design/human-interface-guidelines/context-menus)，A）。
- 三条硬规则：
  1. **菜单项必须在主界面也有入口**（`Always make context menu items available in the main interface, too`）——长按不能是唯一路径。
  2. 只在当前上下文相关的项里挑，**不可用项隐藏而不是置灰**。
  3. 破坏性项放**最后**并标 destructive（红色）；分隔组**不超过约 3 组**。
- iOS/iPadOS 特有：可带**预览图**（condensed preview），且预览的圆角/裁切在动画过程中不能变（A）。

### 3.6 返回手势与「层级可预测」

- iOS 的侧滑返回是系统约定（`interactivePopGestureRecognizer` 系列），HIG 明确要求**不要与系统手势冲突**，并强调自定义手势只能补充标准手势（[Gestures](https://developer.apple.com/design/human-interface-guidelines/gestures)，A）。
- HIG 对返回的实质要求是**可预测**：toolbar 的标准 Back 语义是「沿层级往回退一步」，**不要用文字「返回」，用系统符号**（[Toolbars · Navigation](https://developer.apple.com/design/human-interface-guidelines/toolbars)，A）。
- 「层级可预测」的工程含义：**任意 deep link / 通知进入后，必须能一路退回到一个明确的根**，而不是把人丢在自己造出来的层级里。

### 3.7 平台差异，一句话结论（准确版）

| 维度 | iPhone | Android/Compose |
| --- | --- | --- |
| 层级模型 | App 内 **push 栈**（UINavigationController 语义），返回按钮存在于每个层级 | **系统返回栈**：返回是系统级动作，由 `NavHost` 的 back stack 承接，还有全系统手势/按键 |
| 返回手势 | **屏幕左缘侧滑**（App 内），全局 | **左右边缘都可侧滑**（手势导航），且属系统而非 App |
| 返回按钮 | 每个子页**都有**顶栏 Back | 顶栏返回是**可选**的（系统返回已能覆盖）；Material 3 的常见做法是保留顶部导航图标以提升可发现性 |
| 关闭 modal | 顶部按钮 / 下滑 | 返回键 / 下滑 / 点外部（Dialog） |

**所以「iPhone 用 push 堆栈 + Android 用返回栈」这个说法要修正为**：iPhone 的返回是**App 实现的导航栈**，Android 的返回是**系统实现的返回派发**（App 只是消费）。落地差异是：Android **必须**正确处理系统返回（含预测性返回），不能只靠顶栏按钮；iOS 反过来不能依赖系统返回。

---

## 4. 排版

### 4.1 SF Pro 与 optical size

- SF Pro：**9 个字重、variable optical sizes、4 个宽度、含 Rounded 变体**，覆盖 150+ 语言（拉丁/希腊/西里尔）（[Fonts · SF Pro](https://developer.apple.com/fonts/)，A）。
- **dynamic optical size**：系统字体把离散的 Text / Display 光学尺寸合并成连续设计，**按 pt 自动插值**，因此不需要手选光学尺寸（[HIG · Typography](https://developer.apple.com/design/human-interface-guidelines/typography)，A）。
- 数字默认**比例宽度**；需要列对齐时才用等宽（[Fonts](https://developer.apple.com/fonts/)，A）。

### 4.2 Dynamic Type：13 档，官方给到每个样式的 pt

13 档：**xSmall / Small / Medium / Large(默认) / xLarge / xxLarge / xxxLarge / AX1 / AX2 / AX3 / AX4 / AX5**（[Typography · Specifications](https://developer.apple.com/design/human-interface-guidelines/typography)，A）。

iOS 默认档（Large）与两个极值档（A，同页表格）：

| 样式 | 字重 | xSmall | **Large（默认）** | AX5 |
| --- | --- | --- | --- | --- |
| Large Title | Regular | 31 / 38 | **34 / 41** | 60 / 70 |
| Title 1 | Regular | 25 / 31 | **28 / 34** | 58 / 68 |
| Title 2 | Regular | 19 / 24 | **22 / 28** | 56 / 66 |
| Title 3 | Regular | 17 / 22 | **20 / 25** | 55 / 65 |
| Headline | Semibold | 14 / 19 | **17 / 22** | 53 / 62 |
| Body | Regular | 14 / 19 | **17 / 22** | 53 / 62 |
| Callout | Regular | 13 / 18 | **16 / 21** | 51 / 60 |
| Subhead | Regular | 12 / 16 | **15 / 20** | 49 / 58 |
| Footnote | Regular | 12 / 16 | **13 / 18** | 44 / 52 |
| Caption 1 | Regular | 11 / 13 | **12 / 16** | 43 / 51 |
| Caption 2 | Regular | 11 / 13 | **11 / 13** | 40 / 48 |

（格式：字号 / 行高，单位 pt；AX5 = 最大无障碍档，Body 到 **53pt**——是默认 17pt 的 **3.1 倍**。）

其它硬数值：
- iOS 文字**默认 17pt、最小 11pt**（[Typography · Ensuring legibility](https://developer.apple.com/design/human-interface-guidelines/typography)，A）。
- 无障碍要求文本可放大**至少 200%**（watchOS 140%）（[Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)，A）。
- **避免 Light 以下字重**：推荐 Regular / Medium / Semibold / Bold，避免 Ultralight / Thin / Light（同页，A）。

### 4.3 tracking 与 leading 的随字号规则（能直接抄成算法）

SF Pro 的 tracking 是**按字号查表**，不是常量（[Typography · Tracking values](https://developer.apple.com/design/human-interface-guidelines/typography)，A）：

| 字号 pt | 12 | 13 | 15 | 17 | 20 | 22 | 28 | 34 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| tracking（1/1000 em） | 0 | −6 | −16 | **−26** | −23 | −12 | +14 | +12 |
| tracking（pt） | 0 | −0.08 | −0.23 | **−0.43** | −0.45 | −0.26 | +0.38 | +0.40 |

规律：**12pt 为 0 基准；13–23pt 收紧（17–20pt 最紧，约 −0.43 ~ −0.45pt）；24pt 起转正，28–34pt 约 +0.38 ~ +0.40pt**。
→ 人眼层面的结论：**小字要松、正文要紧、大字要松**，与「所有字号统一 letterSpacing」的常见做法相反。

leading 规律（用官方表算比值）：正文区 13/18 ≈ **1.38**、15/20 = **1.33**、17/22 ≈ **1.29**；大字号单调收紧，34/41 ≈ **1.21**，AX5 53/62 ≈ **1.17**。
→ 结论：**行高比不是常数，字号越大越紧**。用固定 `lineHeightMultiple` 会在 AX 档下把版面撑爆。

### 4.4 字重层次

- 系统用 **symbolic traits** 派生强调：可选 medium / semibold / bold / heavy（[Typography · Specifications](https://developer.apple.com/design/human-interface-guidelines/typography)，A）。
- 官方标出的「默认 → 强调」映射示例：Title 3 `Semibold`、Headline `Semibold`、Body `Regular→Semibold`、Caption 1 `Regular→Semibold`（同页表格）。
- 也就是说：**层级主要靠字号 + 一处字重跳变（Regular→Semibold）表达，不靠 4 种字重堆叠**。

### 4.5 中文：苹方与 SF 的回退

- SF Pro / SF Compact / SF Mono 覆盖的是**拉丁、希腊、西里尔**（[Fonts](https://developer.apple.com/fonts/)，A）；HIG 的 SF 扩展列表里也只有 Arabic / Armenian / Georgian / Hebrew，**没有 Han**。
- 因此 iOS 上中文由系统字形回退到 **PingFang SC（苹方）**渲染，**且不经过 `UIFont` 的 SF 光学尺寸逻辑**——即「SF Pro 的 tracking 表不适用于中文」。（此结论为工程推断：A 级事实是「SF 不含 Han」，B 级是系统回退行为；具体回退映射 Apple 未在 HIG 明文，标注**待核实**。）
- 实践含义：**给中文正文套 SF 的负 tracking 会显得过挤**；中文要单独一套字号/行高，或干脆不加 letterSpacing。

### 4.6 数字与等宽数字

- SF 数字默认**比例宽度**（更「自然」但列不对齐）；需要对齐时用 **SF Mono**（6 个字重）或 API 的等宽数字开关（[Fonts](https://developer.apple.com/fonts/)，A；[monospacedDigit()](https://developer.apple.com/documentation/swiftui/view/monospaceddigit%28%29)，A）。
- 判据：**同一列里的数字要能上下对齐 → 等宽**；句中顺带出现的数字 → 比例。

> 本项目已用 `CocWarNumericStyles` + `fontFeatureSettings = "tnum"`（TABULAR_FIGURES），**方向正确**。缺口是「等宽只用在样式上、没用在布局上」——见第 10 节第 8 条。

---

## 5. 色彩与材质

### 5.1 语义色的层级（不是色板，是「用途」）

iOS 前景语义色（[Color · iOS](https://developer.apple.com/design/human-interface-guidelines/color)，A）：

| 语义 | 用途 | API |
| --- | --- | --- |
| Label | 主内容文本 | `label` |
| Secondary label | 次级内容 | `secondaryLabel` |
| Tertiary label | 三级内容 | `tertiaryLabel` |
| **Quaternary label** | 四级（水印级） | `quaternaryLabel` |
| Placeholder text | 占位符 | `placeholderText` |
| Separator / Opaque separator | 可透/不透分割线 | `separator` / `opaqueSeparator` |
| Link | 链接 | `link` |

背景色是**两套三档**：`system / secondarySystem / tertiarySystem` 与 grouped 版 `systemGrouped / secondarySystemGrouped / tertiarySystemGrouped`；分组列表用 grouped 套，其余用普通套（同页，A）。层级语义：**primary = 整页底、secondary = 组、tertiary = 组内再分组**。

硬规则：`Avoid redefining the semantic meanings`——**不许把 separator 当文字色、不许把 secondaryLabel 当背景色**（同页，A）。

### 5.2 系统色与 accent color

- 系统色会随浅/深/增强对比度**自动变**，且**不要在代码里硬编码文档里的色值**（`Documented color values are for your reference`）（[Color · System colors](https://developer.apple.com/design/human-interface-guidelines/color)，A）。
- accent color 的正确用法：**涂在 prominent 按钮的「背景」上，而不是图标/文字上**（`apply color to the background rather than to symbols or text`）；若内容层本身很花，控件层转**单色**，或换一个区分度足够的 accent（[Color · Liquid Glass color](https://developer.apple.com/design/human-interface-guidelines/color)，A）。

### 5.3 深色模式不是反色

原文：`these colors aren't necessarily inversions of their light counterparts: while many colors are inverted, some are not`（[Dark Mode · Dark Mode colors](https://developer.apple.com/design/human-interface-guidelines/dark-mode)，A）。
机制：深色下**背景更暗、前景更亮**，并**用 vibrancy + 更高感知对比度**维持可读性（同页，A）。
禁令：**不要提供 App 自己的外观开关**（会让人以为 App 坏了），除非是沉浸式媒体类（同页，A）。

### 5.4 Liquid Glass（iOS 26 引入，iOS 27 修订）

- 它是**功能层材质**：让内容在下面滚动、透出，同时保证控件可读（[Materials · Liquid Glass](https://developer.apple.com/design/human-interface-guidelines/materials)，A）。
- 两个变体：**regular**（模糊 + 调亮度，多数系统组件用它，适合文字多的场景如 alert/sidebar/popover）与 **clear**（高透明，适合盖在照片/视频上）；用 clear 且底图偏亮时，加**35% 不透明度的暗色压暗层**（A）。
- **不要用在内容层**；自定义控件也要少用（A）。配套概念 **scroll edge effect**：给工具栏与滚动内容做视觉分离，优先 `automatic` 样式（[Scroll views](https://developer.apple.com/design/human-interface-guidelines/scroll-views)，A）。
- iOS 27 的现实变化：新增全局透明度滑杆（C，见第 0 节），意味着**同一套材质在不同用户设置下观感差异会变大**——设计上不能依赖材质的固定观感传达层级。

### 5.5 vibrancy（在材质上的前景色）

iOS/iPadOS 提供 vibrancy 值：labels 四级（`label` > `secondaryLabel` > `tertiaryLabel` > `quaternaryLabel`），fills 三级（`fill` / `secondaryFill` / `tertiaryFill`），separator 单级（[Materials · iOS](https://developer.apple.com/design/human-interface-guidelines/materials)，A）。
禁令：**quaternary 不要压在 thin / ultraThin 材质上**（对比度太低）（A）。

### 5.6 对比度下限（可直接当验收线）

| 文本条件 | 最低对比度 | 出处 |
| --- | --- | --- |
| ≤ 17pt，任意字重 | **4.5:1** | [Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)（A，WCAG AA） |
| 18pt，任意字重 | **3:1** | 同上 |
| 任意字号 + Bold | **3:1** | 同上 |
| 通用下限 / 小字推荐 | **≥4.5:1**，自定义前景背景追求 **7:1** | [Dark Mode](https://developer.apple.com/design/human-interface-guidelines/dark-mode)（A） |

另：**不许只靠颜色传达状态**，必须加形状/图标/文字（[Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)，A）。

---

## 6. 图标：SF Symbols

- 规模与规格：**7,000+ 符号、9 个字重、3 个尺度**（small / medium 默认 / large），尺度**相对 SF 字体的 cap height 定义**；9 个字重与 SF 字重一一对应（[SF Symbols](https://developer.apple.com/sf-symbols/) 与 [HIG · SF Symbols](https://developer.apple.com/design/human-interface-guidelines/sf-symbols)，A）。
- **为什么要 3 个尺度**：在不破坏「与文字同字重」的前提下调整强调度（A）。这就是「图标与文本光学对齐」的实现方式——对齐靠**字重 + 相对 cap height 的尺度**，不是靠肉眼调 padding。渲染模式 4 种：monochrome / hierarchical / palette / multicolor；hierarchical 用**同一色的不同不透明度**分层做纵深（A）。
- 变体语义：**outline 最常用**（像文字，适合工具栏/列表并排）；**fill 更强调，是 tab bar、滑动操作、用 accent 表达选中态的首选**；slash = 不可用；enclosed（圆/方包裹）= 提升小尺寸可辨识度（A）。动画有 Appear / Disappear / Bounce / Scale / Pulse / Variable color / Replace，iOS 27 年鉴再加 Draw 类（[SF Symbols](https://developer.apple.com/sf-symbols/)，A）。

---

## 7. 反馈与状态

### 7.1 触感：HIG 只承认三类

标准反馈生成器分三族（[Playing haptics · iOS](https://developer.apple.com/design/human-interface-guidelines/playing-haptics)，A）：

| 族 | 语义 | API |
| --- | --- | --- |
| Notification | 任务**结果**（成功/警告/失败） | [UINotificationFeedbackGenerator](https://developer.apple.com/documentation/uikit/uinotificationfeedbackgenerator) |
| Impact | 物理力度隐喻（撞到、吸附到位） | [UIImpactFeedbackGenerator](https://developer.apple.com/documentation/uikit/uiimpactfeedbackgenerator) |
| Selection | **值变化**（滚动刻度、切换） | [UISelectionFeedbackGenerator](https://developer.apple.com/documentation/uikit/uiselectionfeedbackgenerator) |

规则：**同一个动作必须对应同一种触感**；触感只做**补充**，不能是唯一反馈；**要可关闭**；短事件优先，少用长震动（同页，A）。

### 7.2 加载与进度

- 宗旨：`The best content-loading experience finishes before people become aware of it`——**先给内容/占位，再补真数据**（[Loading](https://developer.apple.com/design/human-interface-guidelines/loading)，A）。
- **determinate vs indeterminate**：知道时长用 determinate，不知道才用 spinner；**能从不确定切到确定就切**；**不要从环形 spinner 变成条形进度条**（形状跳变会困惑）（[Progress indicators](https://developer.apple.com/design/human-interface-guidelines/progress-indicators)，A）。
- 进度必须**持续动**（静止 = 以为卡死）；进度条**匀速**推进，别 5 秒到 90% 再卡 5 分钟；文案要具体，**避免「加载中」这种废话**（A）。

### 7.3 空态

- **tab 内容为空也要保留入口并解释原因**（[Tab bars](https://developer.apple.com/design/human-interface-guidelines/tab-bars)，A）。
- 启动/异常时**不要弹 alert**，而是「显示缓存或占位数据 + 不打扰的说明标签」（[Alerts](https://developer.apple.com/design/human-interface-guidelines/alerts)，A）。

### 7.4 错误提示：inline 优先，alert 例外

原文三条（[Alerts](https://developer.apple.com/design/human-interface-guidelines/alerts)，A）：
1. `Avoid using an alert merely to provide information`——纯告知不要用 alert。
2. `Avoid displaying alerts for common, undoable actions`——常见且可撤销的（含删除）**不要弹**。
3. 只有「**不常见 + 不可撤销**」才值得打断。

结构上限：alert = **标题 + 可选说明 + 最多 3 个按钮**（A）。
Action sheet vs alert：**要给出多个与本次操作相关的选择** → action sheet；只是确认/取消 → alert（[Action sheets](https://developer.apple.com/design/human-interface-guidelines/action-sheets)，A）。破坏性按钮在 action sheet 里放**最上**并标 destructive；Cancel 放最下（A）。

### 7.5 撤销 vs 确认

- **可撤销就是用撤销，不是用确认框**：`Help people recover from mistakes`（[Design principles · Agency](https://developer.apple.com/design/human-interface-guidelines/design-principles)，A）。
- 撤销要**说明撤销了什么**、**能连续撤销多次**、**要显示结果**（否则用户以为没生效会重复点）（[Undo and redo](https://developer.apple.com/design/human-interface-guidelines/undo-and-redo)，A）。
- 结论公式：**可撤销 → 直接执行 + Undo**；**不可撤销 + 少见 → ConfirmDialog**；**不可撤销 + 常见 → 重设计，别让这条路存在**。

---

## 8. 无障碍

| 项 | 要求（数值） | 出处 |
| --- | --- | --- |
| 文本放大 | ≥ **200%**（watchOS 140%） | [Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)（A） |
| 触控尺寸 | 默认 **44×44pt**，最小 28×28pt | 同上（A） |
| 对比度 | 见 5.6 表 | 同上（A） |
| 状态传达 | **不能只靠颜色** | 同上（A） |
| 动效 | `Reduce Motion` 开启时减少/替换动效；**不能把动效作为唯一信息载体**；避免快速闪动 | [Motion](https://developer.apple.com/design/human-interface-guidelines/motion)（A）+ [Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)（A） |
| 透明度 | `Reduce Transparency` / `Increase Contrast` 下材质观感会变，**必须在三种设置下各看一遍** | [Materials](https://developer.apple.com/design/human-interface-guidelines/materials)（A） |
| VoiceOver | 所有关键元素**必须有替代标签**；装饰性图片**必须排除**；用标题/分区帮助导航；分组顺序要说明 | [VoiceOver](https://developer.apple.com/design/human-interface-guidelines/voiceover)（A） |

VoiceOver 的三条工程化翻译：
1. 每屏**一个唯一标题**（第一个被朗读的内容，必须说清「这是哪」）。
2. **装饰图标标 `accessibilityHidden`**，否则朗读噪音淹没内容。
3. 内容/布局变化要**主动播报**（`announcement`），否则使用者的心智地图会失效。

---

## 9. 明确**不该**照搬到 Android 的部分

| Apple 做法 | 为什么不适用 | Android 应该怎么做 |
| --- | --- | --- |
| Liquid Glass 浮层 + 内容透出 | 无法在 Compose 里等价实现（依赖系统级实时采样与折射，只能做模糊近似），且 M3 语义是 **surface + elevation tint**，硬做会出现「糊但不透」的假玻璃 | 用 `MaterialTheme.colorScheme.surfaceContainer*` 的层级 + `tonalElevation`；**不要**手搓半透明叠层假装玻璃 |
| large title 随滚动收缩 | M3 的 `LargeTopAppBar` 有等价物，但**数据密集列表页滚动区往往不足**（一屏 6–10 行），收缩动画没有信息收益 | 只在一级列表页（战报/统计/花名册）考虑；详情页、筛选页保持 inline |
| edge-swipe 返回 | Android 的返回是**系统所有权**，从屏幕两边都能触发，App 自绘会与手势导航冲突 | 不自绘滑动返回；用系统返回栈 + 预测性返回 |
| 44pt 触控 | 44pt 是比 48dp **更松**的下限，照抄会把热区做小 | 保持 48dp（现有 token 已正确） |
| SF Pro 的 tracking 表 | 中文走苹方，SF 的负 tracking 套到汉字上会过挤；且 Compose 无法使用 SF | 中文用系统默认字体的**字重 + 字号**做层级，`letterSpacing` 保持 0 或极小 |
| iOS 的 vibrancy 四级 label | Compose 没有材质上的 vibrancy，语义色只有「字色 + 透明度」 | 用现有 `textPrimary/Secondary/Tertiary` 三档，**不要**强凑第四档 |
| 触感三族 | Android 只有 `HapticFeedbackType`（LongPress/TextHandleMove/Confirm…）与 `Vibrator`，没有等价的语义分族 | 只映射两档：**确认/成功** 与 **错误/警告**；其余不加 |

---

## 10. 对 COC 战报工具（Android/Compose）的可借鉴点

> 现状依据：`docs/UI-DESIGN-SPEC.md` v1.0、`core/ui/theme/{Color,Type,Dimens,Shape}.kt`、`core/ui/components/` 13 个组件（含后续补齐的 `AppBottomBar`、`MonthPickerDialog`）。对比度数字为 2026-11 本地实算（同批次 `03-minimal-ui-cases.md` 有完整实测表）。

**1. 文字与状态色的对比度分级**
- 现状问题：浅色下 `textTertiary(#9A9E96)` 对 `background(#F7F6F1)` 只有 **2.52:1**、对 `surface` 2.73:1；`warning` 3.32、`star` 3.18、`success` 4.13、`info` 4.12——按 Apple 的「≤17pt → 4.5:1」全部不达标（只有 ≥18pt 或 Bold 才能按 3:1 过关）。
- 借鉴做法：Apple 把阈值按**字号分档**（≤17pt 4.5:1；18pt 或 Bold 3:1），而不是一个笼统数字。
- 落到本项目：`Color.kt` 的 `CocWarColors` 调 `textTertiary`（压到 ≈4.5:1）与 `warning`/`star`；受影响组件是 `StatusChip`、`StarRating`、`StatItem`。给 `DesignTokenGuardTest` 增加「语义色 × 背景」对比度断言。
- 风险：`StatusChip` 用的是 `*Container` 底色，改前景色会连带改掉容器色；深色档已达标（`textTertiary` 4.67），**只改浅色**，否则白改。

**2. 视觉小 → 必须补透明热区**
- 现状问题：`chipHeight = 26dp`、`starSizeCompact = 12dp`，如果可点（筛选标签、成员表星数），实际热区远小于 48dp，会出现「点不中」。
- 借鉴做法：iOS 把「视觉尺寸」与「命中区域」分开——按钮命中区 ≥44×44pt，而控件本身可以更小。
- 落到本项目：在 `CocWarSizes` 里补 `minTouchTarget` 的**容器化用法**，对 `StatusChip`/星数用 `Modifier.minimumInteractiveComponentSize()` + 透明 padding 包裹。
- 风险：成员表一行要放 6 颗星，撑到 48dp 会把行高顶到 80dp+；建议成员表的星数**不可点**，点击整行进详情。

**3. 标题栏：一级列表页才用可收缩大标题**
- 现状问题：`AppTopBar` 固定 56dp，`UI-DESIGN-SPEC 6.3` 只写了「简洁标题栏」，没有区分一级/次级页面，所有页面视觉权重一样，用户没有「我在第几层」的线索。
- 借鉴做法：Apple 用 large title 只在顶层出现并随滚动收缩，详情页用 inline——**层级用标题形态表达**。
- 落到本项目：战报列表 / 统计三视图 / 花名册三个一级页用 `LargeTopAppBar` + `scrollBehavior`；详情、筛选、导入保持现有 `AppTopBar`。新增大标题字号 token（对应 Apple 34/41，取 28–32sp 更合中文）。
- 风险：320dp 小屏 + 筛选 chips 同屏时大标题会把内容挤到第二屏；且 `DesignTokenGuardTest` 禁止裸 `TopAppBar`，新组件必须走 token。

**4. 筛选面板改成「半屏 sheet」而不是整页**
- 现状问题：战报列表的「类型 + 任意月份」筛选如果占整页，进出两次就丢了列表上下文。
- 借鉴做法：sheet 的 **medium detent ≈ 全高一半**，加 grabber，支持下滑关闭；**只给 medium 就永不全屏**——正好是筛选器要的行为。
- 落到本项目：新建 `FilterSheet`（`ModalBottomSheet` + 自定义 detent），替换筛选页；`MonthPickerDialog` 保持对话框（它只是选一个值）。
- 风险：`ModalBottomSheet` 在 Compose 里 insets 与键盘处理复杂；320dp 上半屏可能只剩 2 行可见，必须实测。

**5. 空/加载态：先给结构，再给数据**
- 现状问题：`LoadingState` 是转圈，`EmptyState` 只表达「没有」；统计三视图有五类空态，只说明「为什么空」而不给「下一步做什么」，用户会卡住。
- 借鉴做法：Apple 要求「尽快显示点东西」「绝不把动效当唯一信息载体」「空态要解释原因」。
- 落到本项目：`LoadingState` 增加行骨架（复用真实行高）；`EmptyState` 的 API 从 `(icon, text)` 扩成 `(icon, title, reason, action?)`，五类空态各写一条 reason + 一个主操作（如「导入第一场战报」）。
- 风险：骨架行高必须与真实行一致，否则数据到达时整页跳动；`EmptyState` 改签名会波及全部调用点，必须与测试同批改。

**6. 错误分级：inline 常驻，alert 只留给不可逆**
- 现状问题：`ErrorState` 是整页级组件，但保存失败、字段校验、导入行错误这类**局部可恢复**错误没有落点，容易被做成弹窗；而弹窗一多，人就学会盲点确定。
- 借鉴做法：Apple 明确「纯告知不用 alert」「常见且可撤销的不要弹」，只有不常见+不可撤销才打断；alert 最多 3 个按钮。
- 落到本项目：字段级 → 输入框下方 inline 文案；操作失败 → `Snackbar` + 重试；只有「清空数据 / 恢复备份 / 批量硬替换」走 `ConfirmDialog`，并把按钮收敛到 2 个（危险 + 取消）。
- 风险：现有 1409 个单测里可能大量断言弹窗文案与结构，改分级会连带改测试，必须同批提交。

**7. 撤销优先于确认（把 `ConfirmDialog` 的使用面压下来）**
- 现状问题：删除战报已有 Snackbar 撤销，但花名册移出、成员合并、身份纠正是否也有撤销路径没有统一约定；`10.4 危险操作` 的默认动作是「弹确认」，容易变成到处都是确认框。
- 借鉴做法：可撤销 → 直接执行 + Undo（可连续撤销、要显示撤销结果）；不可撤销才确认。
- 落到本项目：把 `ConfirmDialog` 收敛为「不可逆白名单」（清空、恢复备份、硬替换）；其余统一 `Snackbar` + Undo，文案写清「撤销了什么」。
- 风险：Undo 必须是**新事务**而非回滚（红线：多表写入一个事务、失败整体回滚），实现上要写补偿操作而不是数据库回滚。

**8. 等宽数字要落到「布局」而不只是「样式」**
- 现状问题：`CocWarNumericStyles` 已开 `tnum`，但如果列宽靠 `wrapContent`，等宽数字在换行/右对齐时仍会左右横跳（如成员表 6 列数字、统计卡片的百分比）。
- 借鉴做法：SF 数字默认比例宽度，**只在需要按列对齐时**才用等宽——所以等宽的前提是「列有固定宽度」。
- 落到本项目：统计三视图与成员表的数值列给固定 `weight`/`widthIn` + `textAlign = End`，与 `CocWarNumericStyles` 配套；`StatItem` 的数值槽位统一最小宽度。
- 风险：320dp 下固定列宽会挤压成员名，必须允许成员名 `maxLines=1 + ellipsis` 且长名不撑破行。

**9. 图标：选中态填充、未选中轮廓，且随字号缩放**
- 现状问题：`AppBottomBar` 四项固定（首页/战争/成员/更多），若选中态只靠颜色区分，则「不只靠颜色」的红线不满足；图标尺寸也是固定 `iconLarge = 24dp`。
- 借鉴做法：iOS tab bar 偏 **filled**、工具栏偏 **outline**；符号有 3 个尺度且相对文字 cap height。
- 落到本项目：`AppBottomBar` 未选中 outline + 选中 filled（同时保留颜色与字重变化）；图标尺寸跟随 `fontScale`（`LocalDensity.current.fontScale`）做有限缩放，不无脑放大。
- 风险：Material Icons 的 filled/outlined 并非一一对应，需要手工维护映射表；图标随字号放大会让 320dp 底栏溢出，需要上限（如 `min(iconLarge * fontScale, 28dp)`）。

**10. 动效：给一个统一开关，而不是每页各写 `animate*AsState`**
- 现状问题：`UI-DESIGN-SPEC 10.2` 只说「动画保持克制」，没有落实机制；页面切换、列表项进入动画一旦散落各处，就没法整体关掉。
- 借鉴做法：Apple 要求动效**有目的、可取消、频繁交互不加动效**，并且 `Reduce Motion` 开启时必须降级；「把动效作为唯一信息载体」是禁止项。
- 落到本项目：在 `core/ui/theme` 增加 `LocalCocWarMotion`（时长/缓动 token + `enabled` 开关），`enabled` 读系统 `ANIMATOR_DURATION_SCALE`；列表页禁入进入动画，只保留状态切换的淡入淡出。
- 风险：Compose Preview 里读不到系统的 `ANIMATOR_DURATION_SCALE`，必须有默认分支，否则所有 Preview 走异常路径。

**11. 底部栏与安全区/键盘：insets 只算一次**
- 现状问题：320dp 小屏 + 手势导航条 + `AppBottomBar`（更多页含输入框），最容易出现「底栏压在导航条上」或「键盘弹出后输入框被盖」。
- 借鉴做法：iOS 把 safe area 作为布局一等公民（内容必须不与 Dynamic Island/系统栏相交），键盘用 `keyboardLayoutGuide` 参与约束。
- 落到本项目：统一在 `Scaffold` 层处理 `contentWindowInsets`；`AppBottomBar` 内加 `navigationBarsPadding()`；含输入的页面加 `Modifier.imePadding()`，且**只在一处**加。
- 风险：`imePadding` 与 `navigationBarsPadding` 叠加会重复留白；需在 320dp + 手势导航 + 键盘弹出的组合场景下逐页截图核对。

---

## 11. 来源清单（全部 2026-11-06 实测可访问）

- HIG 首页与总纲：[HIG](https://developer.apple.com/design/human-interface-guidelines/)、[Design principles](https://developer.apple.com/design/human-interface-guidelines/design-principles)
- 布局与导航：[Layout](https://developer.apple.com/design/human-interface-guidelines/layout)、[Designing for iPhone Duo](https://developer.apple.com/design/human-interface-guidelines/designing-for-iphone-duo)、[Keyboard layout guide](https://developer.apple.com/documentation/uikit/uiview/keyboardlayoutguide)、[Tab bars](https://developer.apple.com/design/human-interface-guidelines/tab-bars)、[Toolbars](https://developer.apple.com/design/human-interface-guidelines/toolbars)、[Sheets](https://developer.apple.com/design/human-interface-guidelines/sheets)、[Modality](https://developer.apple.com/design/human-interface-guidelines/modality)、[Context menus](https://developer.apple.com/design/human-interface-guidelines/context-menus)、[Gestures](https://developer.apple.com/design/human-interface-guidelines/gestures)
- 排版与图标：[Typography](https://developer.apple.com/design/human-interface-guidelines/typography)、[Fonts](https://developer.apple.com/fonts/)、[monospacedDigit()](https://developer.apple.com/documentation/swiftui/view/monospaceddigit%28%29)、[SF Symbols（HIG）](https://developer.apple.com/design/human-interface-guidelines/sf-symbols)、[SF Symbols（官方站）](https://developer.apple.com/sf-symbols/)
- 色彩材质与反馈：[Color](https://developer.apple.com/design/human-interface-guidelines/color)、[Materials](https://developer.apple.com/design/human-interface-guidelines/materials)、[Dark Mode](https://developer.apple.com/design/human-interface-guidelines/dark-mode)、[Scroll views](https://developer.apple.com/design/human-interface-guidelines/scroll-views)、[Playing haptics](https://developer.apple.com/design/human-interface-guidelines/playing-haptics)、[Loading](https://developer.apple.com/design/human-interface-guidelines/loading)、[Progress indicators](https://developer.apple.com/design/human-interface-guidelines/progress-indicators)、[Alerts](https://developer.apple.com/design/human-interface-guidelines/alerts)、[Action sheets](https://developer.apple.com/design/human-interface-guidelines/action-sheets)、[Undo and redo](https://developer.apple.com/design/human-interface-guidelines/undo-and-redo)、[Buttons](https://developer.apple.com/design/human-interface-guidelines/buttons)
- 无障碍：[Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)、[VoiceOver](https://developer.apple.com/design/human-interface-guidelines/voiceover)、[Motion](https://developer.apple.com/design/human-interface-guidelines/motion)
- 版本事实：[Apple Developer News（2026-11-03 iOS 27.3 beta）](https://developer.apple.com/news/?id=6gpufove)、[MacRumors（iOS 27 发布日）](https://www.macrumors.com/2026/09/09/apple-announces-ios-27-release-date/)、[TOI（iOS 27 Liquid Glass 修订）](https://timesofindia.indiatimes.com/technology/tech-news/apple-gives-liquid-glass-a-do-over-at-wwdc-2026-adds-a-transparency-slider-in-ios-27-and-macos-golden-gate/articleshowprint/131593381.cms)
- WWDC 会话：[Meet Liquid Glass（WWDC25-219）](https://developer.apple.com/videos/play/wwdc2025/219/)、[Get to know the new design system（WWDC25-356）](https://developer.apple.com/videos/play/wwdc2025/356/)、[What's new in SF Symbols 7（WWDC25-337）](https://developer.apple.com/videos/play/wwdc2025/337/)
