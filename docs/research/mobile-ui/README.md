# 移动端极简 UI 研究与可借鉴准则

> 版本 v1.0 · 2026-11-06 · 适用：COC 战报工具（Android / Compose / Material 3）
>
> 调研范围：**Apple HIG（覆盖到 iOS 27 期）**、**Material 3 / M3 Expressive**、**11 个主流极简 App**。
> 本文件是决策层总纲；三份深读文档在同目录，逐条给出处：

| 文件 | 内容 | 行数 |
| --- | --- | --- |
| [01-apple-hig.md](01-apple-hig.md) | iPhone 设计特点、HIG 数值、不该照搬项 | 446 |
| [02-material3-android.md](02-material3-android.md) | M3 token 源码值、组件判据、动效、平台演进 | 438 |
| [03-minimal-ui-cases.md](03-minimal-ui-cases.md) | 11 个极简 App 拆解、34 条规则、反模式 | 499 |

**证据分级**（三份文档统一使用，读结论时必须看级别）：

- **A**：Apple / Google 官方原文，或 androidx **生成式 token 源码**。可直接写进规范与代码。
- **B**：权威评测、官方博客、获奖评语。可作设计判断依据，数值需复核。
- **C**：据观察（截图/记忆）。**只能当假设，不得直接写进代码或规范数值。**

---

## 0. 一句话结论

**iPhone 的"高级"不是靠装饰，而是靠"少给零件 + 每个零件都有数值依据"**：内容前置、层级靠标题形态与字重、触控热区独立于视觉尺寸、材质只表达浮层、反馈宁可撤销也不弹窗。
这套东西本项目能学 80%，但**不能学它的"留白换秩序"**——数据工具只能靠**对齐 + 分组 + 稳定列宽**换秩序（详见 §4、§5）。

---

## 1. 十二条结论（先看这个）

1. 极简有**两种"省"**：省信息、省装饰。**数据工具只能省装饰**，省信息会直接变成缺陷（找不到数据）。
2. 极简 App 的克制**几乎不体现在颜色数量上**，而体现在**强调色出现次数**：一屏 ≤ 3 处，填充面积 ≤ 5%。
3. 层级靠**字重 + 灰度 + 位置**切，字号往往只跨 2–3 档，不是把整套 type scale 用完。
4. **降饱和灰 ≠ 降对比度**：用灰表达"次要"，用字号表达"层级"，两件事不能混用（这是浅色主题最常见的翻车点）。
5. 去边框的前提是**行高足够**：行高 ≥ 56dp 才敢删分隔线；< 48dp 必须留线。行高与线二选一。
6. 去卡片的前提是**卡片不承载交互**：可整体点击 / 有独立状态 / 需要分组的数据，必须保留容器。
7. **面差（背景 vs 容器）低于 1.1:1 时用户看不出**——本项目浅色主题正好是 1.065:1，所以"靠背景色分组"实际不可见。
8. 手势只能是**加速器**，不能是入口。HIG 对 context menu 的原话是"主界面也必须提供同样的入口"。
9. **撤销优先于确认**：可逆操作立即执行 + Undo；只有不可逆才弹确认框。弹窗一多，人就学会盲点"确定"。
10. 错误分三级：字段 inline → 操作失败 Snackbar + 重试 → 仅不可逆/致命才 Dialog。
11. 动效只表达**空间关系**（从哪来到哪去）和**状态成立**；"让页面不无聊"的动画都是噪音，且必须能被系统开关整体关掉。
12. **iOS 与 Android 的差异不是风格差异，是三个实现模型的差异**：返回谁派发、材质怎么表达层级、标题栏是否随滚动收缩。

---

## 2. iPhone 软件的六个特征（用户问的"iPhone 有什么特点"）

| # | 特征 | 具体数值 / 判据（A 级） | 对 Android 的意义 |
| --- | --- | --- | --- |
| 1 | **内容前置，chrome 让位**（HIG 三原则 Clarity / Deference / Depth） | 内容页里非内容元素面积占比 ≤ 15% 属于克制区间（B，Bear 官方口径"stay out of your way"） | Compose 同理：顶栏不要放搜索/设置/更多三件套 |
| 2 | **层级靠标题形态**：large title 只在**顶层**出现，随滚动收缩为 inline | 标题 ≤ 15 字符；不用 App 名当标题；一页只放一个主操作（trailing，prominent） | 一级页可折叠大标题，详情页 inline —— 用户能感知"我在第几层" |
| 3 | **触控热区独立于视觉尺寸** | 控件默认 **44×44pt**、最小 **28×28pt**；按钮命中区 ≥ 44×44pt；带边框控件四周 12pt | Android 是 48dp（更严）。本项目 `chipHeight=26dp`、`starSizeCompact=12dp` 必须有独立透明热区，或干脆不可点 |
| 4 | **排版随字号变形** | Dynamic Type **13 档**（Body 默认 17/22pt，最大无障碍档 AX5 到 53/62）；tracking 随字号变化（13–23pt 收紧，17–20pt 最紧）；leading 随字号单调收紧（17/22≈1.29 → 53/62≈1.17） | Compose 只做字号缩放不够：大字号要**同时收紧行高**，否则一屏字距散架 |
| 5 | **材质只表达"浮层"** | Liquid Glass 是浮在内容之上的功能层；vibrancy 保证文字在模糊上可读；深色模式原文是 `not necessarily inversions`（部分是、部分不是） | Compose 无原生 vibrancy，做毛玻璃成本高且本项目红线禁止玻璃拟态 → **用 `surfaceContainer` 档位表达层级，不用模糊** |
| 6 | **反馈宁可撤销也不打断** | 可撤销的常见动作不弹 alert；alert 最多 3 个按钮；触感按类型分（impact / notification / selection），只在**有意义的时刻**触发 | 把 `ConfirmDialog` 收敛成"不可逆白名单"，其余走 Snackbar + Undo |

**iPhone 的导航模型要修正一个通行说法**：iPhone 的"返回"是 **App 自己的导航栈**（每个子页都有顶栏 Back），Android 的"返回"是**系统派发**（App 只消费，还有 predictive back）。所以 Android **必须**正确处理系统返回，不能只靠顶栏按钮；iOS 反过来不能依赖系统返回。

其余关键数值：

- **底部 tab bar 现行 HIG 不再写死"最多 5 个"**，只要求避免溢出（溢出时最右项变 More，而 More 会让内容难被发现）。唯一出现的数字是"自定义 tab 默认建议 ≤ 5 项"。
- **sheet 只有两个系统 detent**：large（全高）与 **medium ≈ 全高一半**。**只给 medium 就永远展不到全高**——正是筛选面板需要的。
- **tab bar 选中态偏好 filled 图标，工具栏偏好 outline**（本项目可用来表达"选中"，同时满足"不只靠颜色"）。

---

## 3. Android / Material 3 的六个锚点

| # | 锚点 | 关键数值（token 源码，A 级） |
| --- | --- | --- |
| 1 | **token 是唯一真源** | `ColorScheme` 48 个角色；type scale **15 档**；shape scale none/4/8/12/16/28/full；elevation 0/1/3/6/8/12dp |
| 2 | **state layer 是固定值** | hover **0.08** / focus **0.10** / pressed **0.10** / dragged **0.16**；disabled 内容 **0.38**、容器 **0.10**（网页版常引的 12% 与 token 不一致，**以 token 为准**） |
| 3 | **层级用容器色，不用阴影** | M2 的 elevation overlay 已停维护；改 `surfaceContainerLowest→High→Highest` 五档（tone 94/92/90、12/17/22）。**`tonalElevation` + `shadowElevation` 同时用 = 双重强调**，这是数据界面"臃肿"的头号来源 |
| 4 | **8dp 主栅格 + 4dp 子栅格** | 间距集合 4/8/12/16/24/32/40；列表项 **56（单行）/72（双行）/88（三行）**；页面边距 16dp（≥600dp→20，≥840→24） |
| 5 | **动效是 token，不是手感** | spring：standard `700/0.90`、expressive `380/0.80`；duration short 50/100/150/200、medium 250/300/350/400；easing emphasized `(0.2,0,0,1)`，decelerate `(0.05,0.7,0.1,1)`（入场），accelerate `(0.3,0,0.8,0.15)`（退场） |
| 6 | **平台强制项** | targetSdk 35（Android 15）起**强制边到边**；targetSdk 36（Android 16）起**逃生口失效**且 predictive back 默认开（`onBackPressed()` 不再被调用）；触控 ≥ 48dp；字号支持 200% 非线性放大 |

**size class 只看窗口，不看设备**：compact < 600dp（1 pane）、medium 600–840（1，可 2）、expanded 840–1200（2 pane）、large 1200–1600（2–3）。**不要写 `isTablet`**。

> 版本事实（2026-11 核实）：material3 **stable = 1.4.0（2025-09-24）**，M3 Expressive 组件仍在 **1.5.0-rc** 系列，1.4.0 stable **一个 Expressive 组件都没有**。本项目 BOM 2025.06.01 → material3 **1.3.2**，`MotionScheme` 不存在。所以：**现在别按 Expressive 写代码**。

---

## 4. 主流极简 App 的共性（11 个案例）

| App | 强调色 | 文字灰阶 | 一屏信息量 | 秩序来源 | 可迁移的一句话 |
| --- | --- | --- | --- | --- | --- |
| Things 3 | 1（点缀） | 3 | 8–10 行 | 留白 + 字重 | 同字号 + 字重 + 灰度 就能切三层 |
| Bear | 1 | 2 | 9–11 行 | 零 chrome | "stay out of your way" 可量化：chrome ≤ 15% |
| Linear | 1 | 3 | **12–16 行** | **1px 淡线 + 列对齐** | 克制 ≠ 空旷；密集但安静 |
| Structured | 1 + 数据色 | 2 | 12–16 块 | **时间轴代框** | 数据自带结构时，栅格比卡片省 |
| Copilot | 1 + 分类色 | 2–3 | 5–7 组 | 颜色只编码数据 | 语义色是数据编码色，不是美化色 |
| Flighty | 1 | 2–3 | 6–9 组 | 单一主视觉 | 一页只允许一个"主视觉数字" |
| Apple 备忘录/提醒 | 1 | 2 | 10–12 行 | **零边框 + 淡线** | 不确定时抄系统 App，而不是抄设计奖作品 |
| Apple 健康/天气 | 多（数据色） | 2 | 5–8 块 | **必须用卡片** | 颜色丰富的前提是每处颜色都有数据含义 + 图例 |
| Halide | 1 | 2 | 取景器 + 1 条信息带 | 手势替代控件 | 手势可以加速，但屏幕上必须留方向提示 |
| Notion Mobile | 1 | 2 | 8–12 块 | 块级长按菜单 | 学它的结构，**不要学它的入口策略**（可发现性差） |
| Day One | 1 | 2 | 1–3 条 | 大留白 | 衬线/大字/大留白是"阅读语法"，不是"操作语法" |

**共性 5 条**（B/A 级）：① 一个强调色；② 文字灰 2–3 档；③ 字号只跨 2–3 档；④ 主操作永远在拇指区；⑤ 手势都有可见替代入口。

**本项目只能抄的那一条**：抄 **Linear** 的"密集但安静"（12–16 行、1px 淡线 1.1–1.3:1、列对齐），不要抄 Things / Day One 的大留白。

---

## 5. 可直接写进规范的 22 条准则

> 编号 `U-xx`，可在代码评审与测试用例里直接引用。A 级数值已核对，C 级已标注。

### 颜色（U-01 ~ U-05）

| 编号 | 规则 | 数值 / 判据 |
| --- | --- | --- |
| U-01 | 强调色只用于**主操作、选中态、数据编码** | 一屏出现 ≤ 3 处；填充面积 ≤ 5%；禁止用于容器底、图标底、装饰 |
| U-02 | 正文文字对比度 **≥ 4.5:1**；第三档灰只给非正文 | ≥ 18pt 或加粗大字可降到 3:1；**12sp 的辅助文字一律按 4.5:1** |
| U-03 | 状态必须**色 + 形 + 文**三重编码 | 红=错误/危险、橙=待处理、绿=达成；换主题不得改语义 |
| U-04 | 分组不能只靠面差 | 面差 1.05–1.15:1 只是"能感觉到"，**< 1.1:1 视为不可见**，必须叠加间距/缩进/线条 |
| U-05 | 分割线 1.1–1.3:1 | 本项目 `border` 对 `bg` = 1.157:1 ✅；不要再用 ≥ 1.5:1 的黑线 |

### 排版（U-06 ~ U-10）

| 编号 | 规则 | 数值 / 判据 |
| --- | --- | --- |
| U-06 | 一屏 ≤ 3 个字号档 | 层级优先用**字重**与**灰度**，其次才是字号 |
| U-07 | 中文字号阶梯 11/12/14/16/18/22/26/32 | 正文 14–16sp；辅助 ≥ 12sp；11sp 只给标签 |
| U-08 | 数字三件套：**等宽 + 右对齐 + 固定列宽** | 缺任一条，等宽数字就没有意义（现状：`tnum` 已有，列宽未固定） |
| U-09 | 大字号收紧字距 | ≥ 26sp 用 -0.02em，小字号 +0.01em；**中文可不调，英文与数字必调** |
| U-10 | 行高：正文 1.4–1.5×，标题 1.15–1.25× | 参考 iOS Body 17/22 ≈ 1.29；本项目 12/18 = 1.5 偏松，可观察 |

### 间距与密度（U-11 ~ U-14）

| 编号 | 规则 | 数值 / 判据 |
| --- | --- | --- |
| U-11 | 4dp 子栅格 / 8dp 主栅格 | 只用 4/8/12/16/24/32/40 七档 |
| U-12 | 行高 56 / 72 / 88，**行高与分隔线二选一** | ≥ 56dp 可删线；< 48dp 必须留线 |
| U-13 | 留白加在**区块之间**，不加在**行与行之间** | 区块间距 ≥ 行距 2 倍；行间加留白会杀死扫读 |
| U-14 | 320dp 宽度：单行信息槽位 ≤ 4 | 超了就换 72dp 双行，**不要缩字号** |

### 组件形态（U-15 ~ U-16）

| 编号 | 规则 | 数值 / 判据 |
| --- | --- | --- |
| U-15 | 卡片只在「可整体点击 / 有独立状态 / 需要分组」时保留 | 同屏卡片 ≤ 4 个；禁止卡片套卡片；数据表不用卡片，用表头 + 淡线 |
| U-16 | 浮层必须有边界，且只用一种手段 | `surfaceContainer` 档差 **或** 一档阴影，**不要 tonal + shadow 双份** |

### 交互与状态（U-17 ~ U-22）

| 编号 | 规则 | 数值 / 判据 |
| --- | --- | --- |
| U-17 | 手势只能加速，不能是唯一入口 | 删除/编辑/排序/筛选必须有可见入口（HIG context menu 明文要求） |
| U-18 | **撤销优先于确认** | 可逆 → 立即执行 + Snackbar Undo；不可逆（清空/恢复备份/批量硬替换）才 Dialog，按钮 ≤ 2 |
| U-19 | 错误三级分流 | 字段 → inline；操作 → Snackbar + 重试；致命/不可逆 → Dialog |
| U-20 | 动效只做空间关系与状态变化 | 转场 200–300ms，状态 100–200ms；easing `(0.2,0,0,1)`；**必须有全局开关**（跟随系统 animator scale） |
| U-21 | 触控目标 48dp（iOS 44pt），视觉尺寸可小于热区 | 相邻目标间距 ≥ 8dp；小图标靠透明容器扩张热区 |
| U-22 | 无障碍底线 | 不只靠颜色、字号 200% 不截断、图表给文字结论、Dialog/Sheet 焦点正确、图标有语义 |

---

## 6. iOS vs Android：差异对照与"不能照搬"

| 维度 | iPhone | Android / Compose | 本项目怎么做 |
| --- | --- | --- | --- |
| 返回 | App 内导航栈，每页都有 Back | **系统派发** + predictive back（targetSdk 36 后 `onBackPressed()` 失效） | 顶栏返回 + 系统返回都要对；不要拦截返回键自己造栈 |
| 标题 | large title 随滚动收缩 | `TopAppBar`（center/small/large） | 一级页可折叠大字，详情/表单 inline |
| 底栏 | 浮起 + Liquid Glass 半透明 | `NavigationBar` 实心 + active indicator | **保持实心**（红线禁玻璃拟态） |
| 弹层 | sheet + medium detent（≈半屏） | `ModalBottomSheet` + `skipPartiallyExpanded` | 筛选/月份选择用半屏 sheet，不占整页 |
| 图标 | SF Symbols 有 weight/scale，与文本光学对齐 | Material Symbols 单尺寸 | 24dp 固定；**选中 filled / 未选 outlined** |
| 触控 | 44pt | 48dp | 48dp（更严，保留） |
| 材质 | 半透明 + vibrancy | `surfaceContainer` 档位 | 用档位，不用模糊 |
| 类型尺度 | 13 档 Dynamic Type | 15 档 type scale | 现状 11 档够用，不必补齐 |
| 对比度 | 按字号分档 4.5 / 3 | WCAG 同 | 一律按 4.5（本项目辅助字号小） |
| 动效 | spring damping/response | spring stiffness/dampingRatio + duration token | 用 M3 token，不要自创曲线 |
| 手势 | 左缘侧滑（App 实现） | 左右缘系统手势 | **不要抢边缘手势** |
| 大屏 | iPadOS 才有 tab→侧边栏 | size class 决定 pane 数 | ≥ 840dp 才考虑双栏（P2） |

**明确不能照搬的 5 条**：

1. **Liquid Glass / 毛玻璃**：Compose 无原生 vibrancy，且本规范 15.2 明确禁止玻璃拟态。
2. **全站 large title**：数据工具首屏信息量优先，大面积标题会挤掉一屏数据（320dp 上尤其明显）。
3. **modal 里再套一层 modal**：HIG 自己也禁止；Android 上会和系统返回栈打架。
4. **长按菜单当主入口**（Notion 式块菜单）：单人、低频、离线场景下，可发现性比优雅更重要。
5. **大留白 + 大插图空态**：数据工具是"扫读 + 对比"，空态应该是一句话 + 一个动作。

---

## 7. 落到本项目：P0 / P1 / P2

> 每条都给**证据**（可复现）→ 做法 → 验收 → 风险。P0 = 低风险、不动交互模型；P1 = 改交互形态；P2 = 需要依赖或文档变更。

### P0-1 浅色主题灰阶/语义色对比度不合格（**最高优先**）

- **证据（本人实算，WCAG 公式，`sRGB` 相对亮度）**：

| 前景 | 对 background #F7F6F1 | 对 surface #FFFFFF | 对 surfaceSecondary #F0EFE8 | 结论 |
| --- | --- | --- | --- | --- |
| Text Primary #252A26 | 13.50 | 14.61 | 12.67 | ✅ |
| Text Secondary #737970 | **4.13** | **4.47** | **3.88** | ❌ 正文级不达标 |
| Text Tertiary #9A9E96 | **2.52** | **2.73** | **2.36** | ❌❌ 连 3:1 大字门槛都不到 |
| Warning #B77A32 | **3.32** | 3.59 | 3.12 | ❌ |
| Success #43845D | 4.13 | 4.47 | 3.88 | ❌ 边缘不达标 |
| Info #527C9A | 4.12 | 4.46 | 3.87 | ❌ 边缘不达标 |

- **深色主题同样有一处不合格**（与三份深读文档的结论有出入，以本节为准）：Text Tertiary `#7C887E` 对 `surface #202722` = **4.13**、对 `surfaceSecondary #29332C` = **3.54**，均 < 4.5。深色其余语义色全部 ≥ 5.1 ✅。
- **做法（候选值，已按"对三种面同时 ≥ 4.5"求解，取最小改动）**：
  - 浅色：`Text Secondary #696E66`（最小值 4.53，出现在 surfaceSecondary 上；对 background 4.82、对 surface 5.22）、`Warning #926228`（4.56）、`Success #3D7855`（4.53）、`Info #4B718C`（4.52）、`Error #B54A44`（4.53，改动极小）。括号内均为"对三种面的最小值"，下同。
  - **`Text Tertiary` 无法同时满足"三档灰 + 4.5:1"**：求解结果是 `#6A6D67`（4.56 最小值，与 Secondary 的 `#696E66` 几乎同值）。所以二选一：**① 推荐——文字灰收敛为两档**（Primary / Secondary），第三档取消，层级交给字号与字重；② 保留三档但把 Tertiary 限制为"仅图标/装饰图形/≥18sp"，这时可用 `#85887F`（3.13 最小值，不满足正文 4.5:1）。
  - 深色：`Text Tertiary #909A92`（最小值 4.50，出现在 surfaceSecondary 上；对 background 5.94、对 surface 5.25），其余不动。
- **验收**：`DesignTokenGuardTest` 增加 `(前景, 背景, 目标比值)` 三元组断言，覆盖 `text1/2/3 × bg/surface/surface2` 与四种语义色。
- **风险**：`StatusChip` 用 `*Container` 作底，改前景需连带核对容器色；改完必须重跑 `DesignSystemGalleryActivity` 浅/深截图。

### P0-2 分组策略：浅色下"靠背景色分组"实际不可见

- **证据**：`surfaceSecondary` 对 `background` = **1.065:1**；`surface` 对 `background` = 1.082:1（深色为 1.319 / 1.13）。
- **做法**：分组三件套固定为「**12dp 缩进 + 1.157:1 淡线 + 区块间 24dp 间距**」；`surfaceSecondary` 只用于**整块容器**（统计卡、列表卡片），**不用于行交替/行分组**。
- **验收**：320dp 截图不放大也能一眼看出分组边界。
- **风险**：弱化面差后，深色主题里原本靠 1.319 区分的地方会变得依赖线条，需同步检查深色线条（1.414:1）。

### P0-3 死 token：`topBarHeight = 56.dp` 与实际渲染 64dp 不一致

- **证据**：`core/ui/theme/Dimens.kt:33` 定义 `topBarHeight = 56.dp`，全项目 **grep 零引用**；`AppTopBar` 直接用 `TopAppBar`，M3 small top app bar 实际高度 **64dp**。任何按 56dp 预留空间的吸顶/滚动定位都会差 8dp。
- **做法**：二选一——① 删掉 token（承认 64dp）；② **推荐**：`AppTopBar` 内显式 `Modifier.height(sizes.topBarHeight)`，让 56dp 成为事实（320dp 小屏多让出 8dp）。
- **验收**：token 出现真实引用；320dp 上顶栏 + 首行数据不被挤压。
- **风险**：`titleLarge` 垂直居中需跟随调整；将来若做折叠顶栏，固定高度会与折叠动画冲突（本项目不做折叠）。

### P0-4 `surfaceContainer` 五档塌成两档，浮层没有边界

- **证据**：`Color.kt` 中 light 的 `surfaceContainer`/`High`/`Highest` 全为 `#F0EFE8`；dark 的 `High`/`Highest` 同为 `#29332C`。M3 语义档位（94/92/90、12/17/22）全部失效，`ModalBottomSheet`/`Menu`/`Dialog` 的默认容器色与页面同色。
- **做法**：补两档（light `#EDECE4` / `#E7E6DE`；dark `#252E28` / `#2B352E`），并把 `tonalElevation` 全项目固定 **0**（避免 tonal + shadow 双份）。
- **验收**：浅/深两种主题下，Dialog 与 Sheet 与页面有可见边界，且不靠阴影。
- **风险**：卡片观感变化，需重跑 Gallery 截图；`*Container` 派生色不要跟着变。

### P0-5 零动效、零触感、零字距（"极简"变成了"静态"）

- **证据**：`feature/` 下 `animate*` / `tween(` / `AnimatedContent` / `Crossfade` **0 处**；`HapticFeedback` **0 处**；`letterSpacing` **0 处**；`elevation` **0 处**（31 处 `Card(` 全靠平面，方向正确）。
- **做法（最小集，只加三条）**：① 按压反馈 `scale 0.97 + 100ms`（按钮/列表行）；② 状态切换 `fadeIn/Out 120–160ms`（加载→内容、切换 tab）；③ 只在"保存成功 / 删除 / 撤销"给一次轻触感。统一在 `core/ui/theme` 加 `LocalCocWarMotion`（时长/缓动 token + `enabled` 开关，读系统 `ANIMATOR_DURATION_SCALE`）。
- **验收**：Preview 默认走 `enabled=false` 分支不崩；真机开启系统"移除动画"后所有动画降级为淡入。
- **风险**：Preview 读不到系统设置，必须有默认值；触感不要用在滚动/切页上（会变成噪音）。

### P1（改交互形态，需与 PRD/规范同批）

| 编号 | 事项 | 依据 | 落点 |
| --- | --- | --- | --- |
| P1-1 | **一级页用可折叠大字标题，详情页 inline** | Apple large title 语义：层级用标题形态表达 | `EventListScreen` / `StatsScreen` / `RosterScreen` 新增 `LargeAppTopBar`（走 token，避免裸 `TopAppBar`） |
| P1-2 | **筛选从整页改半屏 sheet** | HIG medium detent ≈ 半屏；只给 medium 就永不全高 | 新建 `FilterSheet`；`MonthPickerDialog` 保持对话框（它只选一个值） |
| P1-3 | **`ConfirmDialog` 白名单化 + 撤销统一** | 可撤销不该弹框；不可逆才确认 | 白名单：清空数据 / 恢复备份 / 批量硬替换；其余 `Snackbar` + Undo（Undo 走**补偿写入**，不得依赖数据库回滚） |
| P1-4 | **`EmptyState` 扩成 (title, reason, action)** | 空态 = 一句为什么 + 一个动作 | 统计三视图五类空态各写一条 reason + 主操作 |
| P1-5 | **数字列对齐落地** | 等宽 + 右对齐 + 固定列宽三件套 | `EventDetailMemberTable` / `StatsMembersView` / `StatItem` 数值槽位固定宽度 + `textAlign = End` |

### P2（需要依赖或文档变更）

| 编号 | 事项 | 前置条件 / 风险 |
| --- | --- | --- |
| P2-1 | 大屏双栏（≥ 840dp） | 优先用 `LocalConfiguration.screenWidthDp` 手判 **零依赖**；引入 `material3-window-size-class` 属新增依赖，与红线 9 冲突 |
| P2-2 | BOM 升级到 material3 1.4.0 | **不是 patch**：`MotionScheme` 接管全部组件动效（手感被动变化）、导航栏选中标签改 `secondary`、`material-icons` 不再传递依赖（会编译失败）、Expressive 组件仍不可用 |
| P2-3 | 字距（tracking）进 `Type.kt` | 只对英文/数字有意义，中文收益低；先做 U-09 的 display 档 |

---

## 8. 复核与不确定项（别把下面的当定论）

1. **`WarToolApp.kt:110` 的 `contentWindowInsets = WindowInsets(0,0,0,0)`**：深读 02 把它列为"现在就可能踩"的缺口，**复核后判定为"需要现场验证，不是确定缺陷"**——它是分层做法（外层只让底栏贡献高度），顶部 insets 由**每页 `Scaffold` 内的 `TopAppBar` 默认 `windowInsets`** 承担，底部由 `NavigationBar` 自带 insets 承担。真正需要单独验证的只有三种页面：**无 topBar 的全屏页**（OCR 对照、图片预览）、**含输入框的页面**（键盘 + 手势条叠加）、**只有 `innerPadding` 取 bottom 的容器**。验证方式：320dp 真机三处截图，而不是直接改代码。
2. **iOS 版本事实**：2026-11 实测为 iOS 27 期（27.2 已发布、27.3 beta 开放）；Liquid Glass 已在 iOS 27 被修订（新增透明度调节），但 HIG 的 Materials 正文自 2025-09 后未重写——**引用 HIG 原文 ≠ 引用当前系统行为**。新机型 iPhone Duo（折叠）已有独立 HIG 章节，首次出现"预留区域"概念。
3. **C 级数值**（各 App 的行高、一屏行数）**不得写进规范**，需真机量取后回填。
4. **三份深读里"深色主题全部达标"的说法已被本文件 §7 P0-1 修正**：深色 `textTertiary` 在 `surface`/`surfaceSecondary` 上不达标。

---

## 9. 深读索引与主要来源

- 三份深读：[01 Apple HIG](01-apple-hig.md) · [02 Material 3](02-material3-android.md) · [03 极简案例](03-minimal-ui-cases.md)
- Apple 官方：[HIG](https://developer.apple.com/design/human-interface-guidelines/) · [Layout](https://developer.apple.com/design/human-interface-guidelines/layout) · [Typography](https://developer.apple.com/design/human-interface-guidelines/typography) · [Materials](https://developer.apple.com/design/human-interface-guidelines/materials) · [Tab bars](https://developer.apple.com/design/human-interface-guidelines/tab-bars) · [Sheets](https://developer.apple.com/design/human-interface-guidelines/sheets) · [Context menus](https://developer.apple.com/design/human-interface-guidelines/context-menus) · [Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)
- Google 官方：[M3 color roles](https://m3.material.io/styles/color/roles) · [type scale tokens](https://m3.material.io/styles/typography/type-scale-tokens) · [motion physics](https://m3.material.io/styles/motion/overview/how-it-works) · [Android 15 行为变更](https://developer.android.com/about/versions/15/behavior-changes-15) · [Android 16 行为变更](https://developer.android.com/about/versions/16/behavior-changes-16) · [window size classes](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes) · [insets](https://developer.android.com/develop/ui/compose/layouts/insets)
- token 源码（A 级）：[TypeScaleTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/TypeScaleTokens.kt) · [StateTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/StateTokens.kt) · [MotionTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/MotionTokens.kt) · [ShapeTokens.kt](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ShapeTokens.kt)
- 极简案例一手材料：Things 3（MacStories 评测）、Bear 官网、Halide 官网、Copilot 官网、Apple Design Awards 2026（Structured 评语）——完整清单见 [03 §7](03-minimal-ui-cases.md)。

---

**如何使用本文件**：`§5` 的 22 条准则是可以直接写进 `docs/UI-DESIGN-SPEC.md` 的增量；`§7` 的 P0 五条是当前代码里**已经被实测证明**的问题，建议先做，不需要改交互模型，也不触碰 PRD。
