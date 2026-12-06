# 战簿（COC 部落战报工具 · Android）

一个**单部落、单人使用、默认离线**的《部落冲突》部落战 / 联赛战报记录与统计工具。数据保存在手机本地 Room 数据库，通过明文 ZIP 备份迁移；无账号、无多部落、无云同步。导入有两条途径：**粘贴 CSV**（剪贴板 / `.csv` 文件）与**截图识别**（整批滚动截屏 → 本地裁剪 → 在线 OCR 出 CSV，或分享给外部 AI 后粘回 CSV）。

当前版本：**0.13.0-beta.1**（schema v6；UI v3.0–v3.3「暖砂·墨玉」；新增应用内更新与稳定版 / 预览版双渠道）。预览版，签名安装包见 [Releases](https://github.com/yghdev/coc-tool-next/releases)，版本以 Releases 为准。

## 下载安装（发行版）

从 [Releases](https://github.com/yghdev/coc-tool-next/releases) 下载 `zhanbu-<versionName>.apk`，Android 11+ 设备直接安装。

- [v0.13.0-beta.1](https://github.com/yghdev/coc-tool-next/releases/tag/v0.13.0-beta.1)：预览版。**应用内更新**：设置 → 关于 → 版本可在 App 内检查、下载、校验并交给系统安装器（新增 `REQUEST_INSTALL_PACKAGES`）；**更新渠道**：默认跟随当前安装包，可切换「稳定版 / 预览版」，稳定版只提示正式版。库版本仍为 v6。
- [v0.12.3-beta.1](https://github.com/yghdev/coc-tool-next/releases/tag/v0.12.3-beta.1)：预览版。联赛战报导入修复（第二槽位的 `-1` / `0` 不再被当成第二刀，类型判定不再误判成部落战）。库版本仍为 v6。
- [v0.12.2-beta.1](https://github.com/yghdev/coc-tool-next/releases/tag/v0.12.2-beta.1)：预览版。截图识别不再丢行 / 不再重复行（聚类、重叠去重、同名成员、裁剪几何五处修复），缺行提示改成人话。库版本仍为 v6。
- [v0.12.1-beta.1](https://github.com/yghdev/coc-tool-next/releases/tag/v0.12.1-beta.1)：预览版。识别改为 12 路并发（约 1 分钟 → 8–10 秒）、移除 DeepSeek 兜底引擎；设置页「截图工具」与「在线识别 Key」视觉重做。库版本仍为 v6。
- [v0.12.0-beta.1](https://github.com/yghdev/coc-tool-next/releases/tag/v0.12.0-beta.1)：首个公开发行版（预览标记）。装上后**不能直接回退到更早的自编译版本**；试用前请先导出备份。

- 允许「安装未知来源应用」后安装；同签名版本可直接覆盖升级，**本机数据保留**；
- 默认离线：不配置识别 Key 时，CSV / 备份 / 统计 / 花名册 / 截图工具全部离线可用；联网只有两个出口——主动使用「在 App 内识别」（只上传裁剪图）与检查更新（只访问 Releases 的更新清单与安装包，用户不点「立即更新」不下载）；
- 升级前建议先到「设置 → 备份与恢复」导出一份 ZIP 备份（备份是唯一恢复后路）。

版本内容与校验方式见 [v0.13.0-beta.1 发行说明](docs/发行说明-v0.13.0-beta.1.md)。

## 界面一览

五个一级页面：**战报**（按类型与月份筛选、赛季入口）、**统计**（总览 / 成员数据 / 预警三视图）、**导入**（粘贴 CSV 或截图识别）、**成员**（花名册与成员详情）、**设置**（数据与安全、截图工具、使用说明）。

以下截图取自 debug 构建的**示例数据**（20 名虚构成员、8 场虚构战报，名字与数字全为模拟值）：

| 战报 | 统计 | 成员 |
|---|---|---|
| ![战报](docs/media/01-wars.png) | ![统计](docs/media/02-stats.png) | ![成员](docs/media/03-members.png) |

| 战报详情 | 导入 | 设置（深色） |
|---|---|---|
| ![详情](docs/media/04-detail.png) | ![导入](docs/media/05-import.png) | ![设置深色](docs/media/06-settings-dark.png) |

视觉为 v3.0–v3.3「暖砂 · 墨玉」：暖砂底 `#F4F3EE` + 纯白内容面 + 墨玉主操作 `#0E6B5B`，深浅色两套 Token；底栏 5 槽，中心是导入动作。320dp 小屏与 1.3 倍字号均已回归。

> 想看真实界面：装 debug 包后在「设置 → 调试」点「写入示例数据」，即可得到一套**全为模拟值**的成员与战报，再逐页浏览。

## UI 设计系统（Compose · 2026-11 建立）

依据 [UI-DESIGN-SPEC](docs/UI-DESIGN-SPEC.md) **v3.3（暖砂 · 墨玉）**，已建立可复用的 Compose Design System（v2.0 中性白换向后的第二代视觉，见 [UI 优化方案](docs/UI-优化方案-v3.0-暖砂墨玉.md)）：

- **视觉基线**：暖砂底 `#F4F3EE` + 纯白内容面 + 墨玉主操作 `#0E6B5B`；标题/正文/辅助三级文字，**卡片最多两层**（`SectionCard` → `InsetContainer`）
- **Design Token**：浅/深两套 Material 3 ColorScheme + 扩展语义色（accent/success/warning/error/info/star）、统一 Typography（含等宽数字）、间距 / 尺寸 / 形状 / 动效 Token；feature 层禁止硬编码
- **公共组件**：`AppTopBar` / `AppBottomBar`（5 槽，中心是导入动作）/ `SectionCard` / `InsetContainer` / `SectionDivider` / `PrimaryButton`（Filled / Tonal）/ `SecondaryButton` / `StatusChip` / `ChoiceChip` / `SegmentedModeSwitcher` / `PressScale` / `EmptyState` / `LoadingState` / `ErrorState` / `ConfirmDialog` / `MonthPickerDialog`
- **反馈**：胶囊控件按压缩放 + 形状内按下底；页面转场 280ms、一级 tab 近瞬时；浅色 / 深色 / 320dp 均验证
- **测试**：组件 / 交互 / 多宽度 Robolectric 测试 + WCAG 对比度断言；`DesignTokenGuardTest` 扫描 feature 层

> 组件画廊是 debug-only 自检入口（`DesignSystemGalleryActivity`，不进入 release）：装 debug 包后可逐组件查看浅 / 深两套形态。

后续所有业务页面必须基于该设计系统开发，详见 [UI Design System 验收报告](docs/UI-Design-System-验收报告.md)。真机自检入口（仅 debug）：`DesignSystemGalleryActivity`。

## 当前阶段

**当前：v0.13.0-beta.1（2026-12-06）**：应用内更新（FR-13）——检查、下载、四项校验后交给系统安装器；更新渠道可选「稳定版 / 预览版」，默认跟随当前安装包；沿用 schema v6。

**上一版 v0.12.3-beta.1（2026-12-05）**：联赛战报导入修复——联赛第 5 / 7 列不是槽位，空 / `-1` / `0` 都视为「没有第二刀」，类型判定不再误判成部落战。

**v0.12.2-beta.1（2026-12-03）**：截图识别缺行 / 重复行修复（聚类、重叠去重、同名成员、裁剪几何五处修正）；缺行提示改成人话。

**v0.12.0-beta.1（2026-12-01，首个公开发行版）**：成员同名与回归绑定（DB v5）；花名册截图识别（FR-6.11）；上传行溯源长图（FR-7.7，schema v6）；截图保留期清理（FR-11.8）；UI v3.0–v3.3「暖砂·墨玉」；截图在线识别以 `ocr-kit` 实现（本地裁剪，云端 OCR 文本；DashScope qwen3.5-ocr 单引擎，Key 自填、只上传裁剪图）。详见 [v0.12.0-beta.1 发行说明](docs/发行说明-v0.12.0-beta.1.md)。

**历史：阶段九（2026-11-15，已失效）**：当时曾整体删除云端识别与本地识别内核，导入收敛为「粘贴 CSV」与「分享截图给外部 AI」；该口径已被 PRD v3.5 与 v0.11.0 取代。

**阶段七：M6 原生能力 / M6-B（已完成，v0.10.2 为当时发行版 · 历史）**，详见 [M6 开发报告](docs/阶段七-M6-原生能力-开发报告.md)。新增使用说明（唯一入口，内容在 domain 层）、数据管理「本机占用」（数据库/备份/截图 + 明确截图不在备份内）、统计页月度报告 CSV 与系统分享、启动游戏（三渠道包名探测）、分享截图到外部 AI。M6-B 的悬浮球 / 无障碍滚动截屏 / 截图图库 / 「截图工具」页已完成系统能力 Spike 并实现（见下方「游戏内截屏（M6-B）」）。

**阶段六：M5 数据管理（已完成）**，详见 [M5 开发报告](docs/阶段六-M5-数据管理-开发报告.md)。新增单场 CSV 导出（剪贴板）、全量 11 列 CSV 导出（SAF/Excel/BOM）、14 天备份提醒（逻辑指纹判断）；备份 ZIP 仍是唯一后路。历史迁移（P2 一次性）已实现（读旧 formatVersion 3 备份）；月度报告与存储信息已在 M6 第一批实现。

**阶段五：M4 云端 OCR（历史）**：该阶段能力曾在 2026-11-15 删除；v0.11.0 已以 `ocr-kit` 形式恢复在线识别（见当前版本说明），[M4 开发报告](docs/阶段五-M4-云端OCR-开发报告.md) 仅作历史记录。

### 已实现（阶段一 ~ 阶段十；识别链路见下方「截图识别」）

- **工程骨架**：Gradle KTS 单 module + Version Catalog + Gradle Wrapper 8.11.1，JDK 21 / compileSdk 35 / minSdk 30
- **基础架构**：Hilt DI、Repository 接口（domain）与实现（data）、Room 事务写入
- **主题与导航**：Material 3 浅色 / 深色 / 跟随系统（DataStore 持久化）、类型安全导航壳（一级 5 槽：战报 / 统计 / 导入 / 成员 / 设置 + 二级页）
- **领域模型与纯规则**：`WarEvent` / `Member` / `WarMember` / `Attack` / `RosterEntry` 等模型；有效贡献星数、同名消歧、SAABBCC 命名、职位归一化、排序间隔、月份窗口（固定 UTC+8）
- **本地数据库**：Room 共 8 张表（5 张业务表 + `member_operations` + `screenshot_batches` + `recognition_traces`，schema v6）、DAO、唯一 / 外键 / 约束兜底、schema 导出与迁移机制
- **战报主链路（阶段二 2A）**：
  - 导入：CSV 文本/剪贴板/文件通道、清障与列序守卫、`-1` 与越界值处理、同名消歧、身份匹配三档闸门、预览修正、单事务保存（身份+在册+事件+参战+进攻）
  - 列表：类型/任意年月筛选（空月份可选）+ 持久化、联赛月度分组、三类空态、删除 5 秒撤销
  - 详情：头部改名/改日期、6.3 统计卡、成员表（空刀/关系箭头/待确认标记）、本场改名、编辑进攻、身份纠正与撤销、空刀公示
  - 提示词：战报/花名册提示词生成与复制
  - **备份（2B）**：ZIP 导出（4 文件冻结列序 + meta/logicalHash）、两段式导入（防御式读取 / 四步匹配 / 新增·相同·冲突预览 / 冲突默认保留本机、可逐条采用备份 / 二次导入零变化）、导入前自动备份（保留 5 份，失败中止）、清空后导入（隐藏维护 + 输入「清空」二次确认）
- **统计与赛季（M2）**：
  - 统计页：类型 + 任意月份（含空月份不回落）筛选持久化；总览 Hero/逐场卡片；成员数据（按 memberId、在册全集、零参战沉底、已离队隐藏、逐场明细弹层）；预警（参与未出刀）；五类空态；待确认身份横幅
  - 联赛赛季：列表联赛组头进入；Hero 星数完成/满场率（分母=已录场次）/已录 N/7；场次总览；成员轮换（出战/出刀/缺阵，已离队标注）
  - 20 场手算 fixture（12 部落战 + 8 联赛、跨 3 月）；共享 MonthPicker 组件
  - 重复导入检测（FR-1.7）：同类型 + 同东八区自然日 + 成员名重合 ≥80% 时保存前提示，可仍然新建/取消
- **花名册与成员身份（M3）**：
  - 花名册：职位→sortOrder 排序、名字筛选、加人（身份复用/净增 50）、改职位即时生效、移出+撤销（还原原 sortOrder）、成员详情（入册时间/首次参战兜底）、批量更新（解析容错→四类差异预览→自动备份→硬替换）
  - 全局改名：占用拒绝、影响面二次确认、自动备份、Snackbar 撤销；历史 rawName/playerName 不动
  - 全局合并：同场冲突拒绝、双方在册需选择、单事务迁移参战记录/在册/删除源身份、自动备份、操作记录
  - 成员身份页：待确认清单/批量纠正/合并建议（相似度 ≥0.8 且从未同场）/操作记录/全部成员改名合并
  - database schema **v3**（M3 交付时）：`member_operations`（1→2）+ `war_events.source_batch_id` 与 UNIQUE 索引（2→3）；后续 v4 `screenshot_batches`、v5 同名成员、v6 `recognition_traces`，当前为 **v6**
- **导入的两条途径（PRD FR-1.1 / FR-7）**：
  - **粘贴 CSV**：剪贴板粘贴 / 选择 `.csv` 文件 → 清障与列序守卫 → 预览（身份三档）→ 单事务保存；
  - **截图识别**：从截图图库选整批滚动截屏、或从系统相册选 1 张：
    - **在 App 内识别**（`ocr-kit`）：本地裁剪 → 云端 OCR 文本（DashScope qwen3.5-ocr 单引擎，Key 用户自填）→ CSV → 预览 → 保存；只上传裁剪图；
    - **分享给外部 AI**：系统分享面板（提示词写入剪贴板并随 `EXTRA_TEXT` 发送）→ 外部 AI 返回 CSV → 粘回第 1 条；
  - **默认离线**：不配置 Key 时无网络请求；只有用户主动点「在 App 内识别」时才联网，且只上传裁剪图；分享走系统 `ACTION_SEND`，不由本 App 联网。
- **导航**（UI-DESIGN-SPEC 6.1）：
  - 底部导航 5 槽「战报 / 统计 / 导入 / 成员 / 设置」（中心为导入动作），一级页面无返回箭头，切换保留各 tab 状态；
  - 导入入口固定在底栏中心；上下文入口为空态「去导入」与截屏完成通知（点击直达导入页并预选批次）。
- **游戏内截屏（M6-B）**：
  - 悬浮球（前台服务 + 悬浮窗，可拖动贴边）：单击启动游戏、长按**滚动截屏**；
  - 滚动截屏连续截多张**原尺寸**截图（不拼长图：外部 AI 对图片尺寸有上限，长条图会被压缩丢细节）；
  - 滑动步长先按「列表区域高度」估算、再用实测重叠闭环校正（避免漏行/重复）；
  - 截图存应用私有目录（JPEG），设置 → 截图工具 → 「截图图库」可看缩略图/全屏/删除；
  - 导入页截图模式：从截图图库选整批、或从系统相册选 1 张 → 「分享 N 张给外部 AI」或「在 App 内识别」（FileProvider 授权，不需要相册权限）；
  - 无障碍服务需用户手动开启，更新 App 后系统会关闭，需要重新开启。
- **UI 规范**（`docs/UI-DESIGN-SPEC.md` v3.3）：
  - 全部页面复用 `AppTopBar` / `PrimaryButton` / `SecondaryButton` / `LoadingState` / `EmptyState` 等公共组件；
  - 颜色/字号/圆角/间距只取 Token；`DesignTokenGuardTest` 每次单测扫描 feature 层，禁止硬编码回潮；
  - 页面边距统一 `pageHorizontalPadding()`；星数统一 `StarRating`；统计数字等宽。
- **数据管理（M5）**：
  - 详情页「导出 CSV」→ 复制单场 11 列宽表到剪贴板；
  - 数据管理页「导出 CSV（全部）」→ SAF 保存 UTF-8 BOM 文件，Excel 可直接打开；
  - 14 天备份提醒：从未导出/距上次导出 >14 天且数据指纹变化时黄条提示；
  - CSV 是给人/Excel 的导出，不承诺导回；备份 ZIP 仍是唯一恢复后路。
- **测试与 CI**：全量单测（JVM + Robolectric + Compose 渲染）；GitHub Actions（构建 + 单测）

### 未实现（后续里程碑）

- 显示密度（FR-10.2）、独立关于页（FR-10.4）与多主题（FR-10.1 实际只有浅 / 深 / 跟随）——P2，M7 未做。
- 强制更新不做：更新清单保留 `minSupportedVersionCode` 字段，本期恒为 `null`；应用内更新本身已随 v0.13.0-beta.1 交付。

> App 内识别是可选的：Key 自填、只上传裁剪图；不配置 Key 时可继续用「分享给外部 AI」或 CSV。

## 环境要求

| 项              | 要求                                                      |
| --------------- | --------------------------------------------------------- |
| JDK             | **21**（Temurin 21 验证通过）                             |
| Android SDK     | **Platform 35**（compileSdk 35）+ Build-Tools 35.x（AGP 默认，未 pin） |
| 最低运行版本    | Android 11（API 30，minSdk 30）                           |
| Gradle          | **Wrapper 8.11.1**（随仓库提供，无需本机安装）             |
| 构建入口        | WSL / Linux：`scripts/gradlew.sh`（bash + flock）；Windows：`scripts/gradlew.ps1`（PowerShell 7+，独占锁文件） |
| 首次构建        | 需联网下载 Gradle 发行版与 Maven 依赖（仅构建期）          |

## 构建与测试

```bash
# WSL / Linux 统一入口：固定 JDK 21 / Android SDK，并用 flock 串行化构建
scripts/gradlew.sh :app:assembleDebug

# JVM 单元测试 + Robolectric 数据库测试
scripts/gradlew.sh :app:testDebugUnitTest
```

```powershell
# Windows 统一入口（PowerShell 7）：同样固定工具链，用独占锁文件串行化构建
pwsh -NoProfile -File scripts\gradlew.ps1 :app:assembleDebug

# JVM 单元测试 + Robolectric 数据库测试
pwsh -NoProfile -File scripts\gradlew.ps1 :app:testDebugUnitTest
```

也可以直接使用 Wrapper（CI 即如此）：

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Debug APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。

### Release 包（签名，交付用）

```powershell
# Windows
pwsh -NoProfile -File scripts\gradlew.ps1 :app:assembleRelease
```

```bash
# WSL / Linux
scripts/gradlew.sh :app:assembleRelease
```

- 输出：`app/build/outputs/apk/release/app-release.apk`（R8 + 资源压缩，约 5 MB，以实际构建为准）；
- 签名：读取仓库根 `keystore.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`，**不入库**，见 `.gitignore`）；该文件不存在时不签名，CI 不会因此失败；
- 混淆映射：`app/build/outputs/mapping/release/mapping.txt`（不入库，排查崩溃时对照）；
- 安装验证：`adb install -r app/build/outputs/apk/release/app-release.apk`。

## 目录结构

```text
.
├── app/
│   ├── build.gradle.kts                    # 单 module 构建；release 签名读仓库根 keystore.properties
│   └── src/
│       ├── main/
│       │   ├── java/com/cocwar/next/
│       │   │   ├── app/                    # Application / MainActivity / 导航图
│       │   │   ├── core/
│       │   │   │   ├── database/           # WarToolDatabase / 迁移 / 约束触发器 / DI
│       │   │   │   ├── datastore/          # 主题偏好（Preferences DataStore）
│       │   │   │   ├── platform/           # 启动游戏 / 系统分享 / 悬浮球 / 无障碍截屏 / 应用内更新
│       │   │   │   └── ui/                 # 主题 / ColorScheme / Token / 公共组件
│       │   │   ├── data/                   # local(Room) / mapper / repository / storage
│       │   │   ├── domain/                 # 纯 Kotlin：model / repository / rule / imports / backup / update
│       │   │   │                           #   export / guide / identity / roster / capture / storage / usecase
│       │   │   └── feature/                # eventlist / eventdetail / imports / stats / season
│       │   │                               #   roster / identity / backup / settings / guide / gallery / update
│       │   ├── debug/                      # 设计系统画廊（DesignSystemGalleryActivity，仅 debug）
│       │   ├── res/                        # 资源（主题 / 字符串 / 图标）
│       │   └── AndroidManifest.xml         # 默认离线；INTERNET 仅用于主动识别与更新检查
│       └── test/                           # 全量 JVM 单测（含 5 表约束 / 迁移 / 事务 / Compose 渲染）
├── app/schemas/                            # 导出的 Room schema（入库，供迁移测试）
├── docs/                                   # PRD / 需求追踪矩阵 / RULES / 阶段报告 / 发行说明 / 运行截图
├── gradle/                                 # Version Catalog 与 Wrapper
├── scripts/gradlew.sh                      # WSL / Linux 统一构建入口（固定工具链 + flock 串行化）
├── scripts/gradlew.ps1                     # Windows 统一构建入口（固定工具链 + 独占锁文件串行化）
├── .github/workflows/android.yml           # CI：assembleDebug + testDebugUnitTest
├── build.gradle.kts / settings.gradle.kts
├── CLAUDE.md / AGENTS.md                   # AI 协作入口
└── README.md
```

## 文档索引

| 文档 | 内容 |
| --- | --- |
| [PRD v3.16](docs/PRD-COC-战报工具-Android重写.md) | **唯一需求来源**（领域模型 / 统计口径 / 数据契约） |
| [需求追踪矩阵](docs/需求追踪矩阵.md) | 76 条需求的优先级、里程碑、验收方式与回归锁 |
| [统计口径 RULES](docs/RULES.md) | PRD 第 6 章同步，实现期唯一口径权威 |
| [UI-DESIGN-SPEC v3.3](docs/UI-DESIGN-SPEC.md) | UI 设计规范：暖砂·墨玉 / Token / 组件 / 5 槽导航 / 无障碍 |
| [Design System 验收报告](docs/UI-Design-System-验收报告.md) | Token 与组件清单、Preview/测试与使用指南 |
| [UI 重构 v2.0 报告](docs/UI重构-v2.0-报告.md) | 中性白换向：token/组件/逐页改造与验证证据 |
| [阶段一实施计划](docs/阶段一-实施计划.md) / [阶段一开发报告](docs/阶段一-开发报告.md) | 工程骨架 / 主题 / Room 的落地与真机证据 |
| [M1 报告](docs/阶段二-开发报告.md) / [M2 报告](docs/阶段三-M2-开发报告.md) | 导入·列表·详情·备份；统计三视图与联赛赛季 |
| [M3 报告](docs/阶段四-M3-开发报告.md) / [M4 报告](docs/阶段五-M4-云端OCR-开发报告.md) | 花名册与身份管理；云端 OCR（历史记录；v3.5 起以 `ocr-kit` 恢复在线识别） |
| [M5 报告](docs/阶段六-M5-数据管理-开发报告.md) / [M6 报告](docs/阶段七-M6-原生能力-开发报告.md) | CSV 导出与备份提醒；使用说明·月度报告·启动游戏·截图工具 |
| [阶段八报告](docs/阶段八-本地识别内核-开发报告.md) | 本地识别内核（历史记录；v0.11.0 以 `ocr-kit` 恢复在线识别） |
| [M6-B 系统能力 Spike](docs/M6-B-系统能力Spike.md) | 悬浮球 / 无障碍截屏 / 滚动截屏的可行性实测 |
| [M4 云端评测](docs/M4-DeepSeek-官方API-评测.md) · [Qwen-VL](docs/M4-Qwen-VL-评测.md) · [OCR 选型](docs/M4-OCR-选型验证.md) | 历史评测数据 |
| [v0.13.0-beta.1 发行说明](docs/发行说明-v0.13.0-beta.1.md) | 当前预览版：应用内更新与双渠道、安装、升级、隐私边界、已知限制、校验 |
| [v0.12.3-beta.1 发行说明](docs/发行说明-v0.12.3-beta.1.md) | 上一预览版：联赛导入修复、安装、升级、隐私边界、已知限制、校验 |
| [v0.12.0-beta.1 发行说明](docs/发行说明-v0.12.0-beta.1.md) | 首个公开发行版：功能全集、安装、升级、隐私边界、已知限制、校验 |
| [移动端 UI 研究](docs/research/mobile-ui/README.md) | HIG / Material 3 / 极简 App 调研与可借鉴准则 |
| [CLAUDE.md](CLAUDE.md) / [AGENTS.md](AGENTS.md) | AI 编码工具入口（唯一需求来源与硬性红线） |

## 网络与隐私边界

- **默认离线**：CSV 导入、备份、统计、花名册、截图工具等全部离线可用；没有账号、遥测、后台/自动上传。
- **可选的截图识别**：只有用户主动点「在 App 内识别」时才联网；只上传裁剪后的战报表格图，不上传整屏、不上传相册、不上传备份。Key 由用户自填，不进备份。
- **分享给外部 AI**：走系统分享面板（`ACTION_SEND`），由用户选择的外部应用处理，本 App 不建立网络连接。
- Manifest 申请 `INTERNET` 仅用于上述可选识别与检查更新；不配置 Key / 不检查更新时，App 不会发起网络请求。
- 构建期需要联网下载 Gradle 与 Maven 依赖，这与 App 运行期无关。

## 识别费用（参考）

「在 App 内识别」按 **DashScope qwen3.5-ocr** 的 token 计费（[官方价目](https://help.aliyun.com/zh/model-studio/model-pricing)：输入 0.5 元 / 百万 token，输出 2 元 / 百万 token，华北2·北京）。下面是**实测**数据，不是拍脑袋估的：每条请求的 `usage` 由客户端记下来累加（`ocr-kit` 的 `--live` 与 `rows` 命令会打印 `TOKENS requests=… input=… output=…`）。

| 场景 | 请求数 | 输入 token | 输出 token | 费用 |
| --- | --- | --- | --- | --- |
| 实测：35 人部落战（9 帧截图） | 38 | 21,032 | 5,334 | ≈ 0.021 元 |
| 实测：42 人花名册（10 帧截图） | 43 | 18,393 | 1,538 | ≈ 0.012 元 |
| 估算：**50 人部落战** | ≈ 54 | ≈ 30,000 | ≈ 7,600 | **≈ 0.03 元**（3 分） |
| 估算：**50 人花名册** | ≈ 51 | ≈ 21,800 | ≈ 1,840 | **≈ 0.015 元**（1.5 分） |

也就是说：**导入一场满员部落战约 3 分钱，导入一次满员花名册约 1.5 分钱**，两者加起来不到 5 分。

口径说明：

- **战报**按行条带计费：每条成员行一次请求（1536×130 的条带 + JSON 提示词），重叠行在 OCR 前就按像素去重了，所以请求数略少于「帧数 × 每帧行数」。50 人约 54 次请求。
- **花名册**按名字单元格计费：一次导入 = 1 次名次 montage（用来跨帧去重）+ 每行一次。单元格图比战报条带小得多，所以行数相近但费用更低。
- **识别失败重试**只有在真的重新发了请求时才计费；战报链路没有兜底引擎，花名册只有一把 Key 时同样没有。
- 上面的实测是在 2388×1080 的模拟器截图上跑的。真机分辨率更高时条带更宽，输入 token 会略涨，但量级不变。
- **免费额度**：qwen3.5-ocr 在华北2（北京）有 100 万 token 免费额度（开通后 90 天内）。按上面的实测用量折算，约等于 **26 场满员战报**或 **42 次满员花名册**（战报单场约 3.8 万 token，花名册单次约 2.4 万 token）。额度用完才开始计费。
- 走 Batch 异步接口可再打五折（本 App 用的是实时接口，不适用）。

## 版本

`0.13.0-beta.1`（预览版）：应用内更新与稳定版 / 预览版双渠道；沿用 schema v6。安装包见 [Releases](https://github.com/yghdev/coc-tool-next/releases)。

## 许可

[MIT](LICENSE) © 2026 flechazo。可自由使用、修改、分发与商用，保留版权声明即可。

## 参与

- 构建与测试：`pwsh -NoProfile -File scripts/gradlew.ps1 :app:testDebugUnitTest`（Windows）或 `scripts/gradlew.sh :app:testDebugUnitTest`（Linux / WSL）；
- 动手前先读 [AGENTS.md](AGENTS.md) / [CLAUDE.md](CLAUDE.md) 与 [PRD](docs/PRD-COC-战报工具-Android重写.md)，硬性红线在第 7 节；
- 截图与测试素材请使用 debug 构建的「示例数据」（全为模拟值），不要提交真实部落数据。