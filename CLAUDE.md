# CLAUDE.md — 战簿（COC 部落战报工具）· AI Agent 入口

> 本文件面向在本仓库工作的 AI 编码工具（Claude 等）。**动手前先读完本文件与唯一需求来源。**

## 1. 项目一句话

战簿（COC 部落战报工具）· Android 端重写：**单部落、单人使用、默认离线**的部落冲突战报记录与统计工具。导入两条途径：粘贴 CSV（剪贴板 / `.csv` 文件）与截图识别（可选在线 OCR，Key 自填、只上传裁剪图）。`INTERNET` 仅用于用户主动的识别与用户点按/冷启动时的更新检查（FR-13）。Room 是唯一数据权威，ZIP 备份是唯一后路（PRD 1.1 D1–D3）。

## 2. 唯一需求来源（不得替代）

| 文档                                                                  | 作用                                                                          |
| --------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| [docs/PRD-COC-战报工具-Android重写.md](docs/PRD-COC-战报工具-Android重写.md) **v3.16** | **唯一需求来源**。任何实现决策都必须能追溯到本文某一章 |
| [docs/需求追踪矩阵.md](docs/需求追踪矩阵.md)                          | FR 编号 / 优先级 / 里程碑 / 验收方式 / 回归锁对照；条数以该文件为准            |
| [docs/RULES.md](docs/RULES.md)                                        | 统计口径实现期唯一权威（PRD 第 6 章同步）                                     |
| [docs/阶段二-开发报告.md](docs/阶段二-开发报告.md)                    | 历史阶段报告：M1 范围、出口验收与真机证据                                     |
| [docs/发行说明-v0.13.0-beta.1.md](docs/发行说明-v0.13.0-beta.1.md)     | 当前发行版功能全集、安装、隐私边界与已知限制                                  |
| [docs/UI-DESIGN-SPEC.md](docs/UI-DESIGN-SPEC.md) **v3.3** | **UI 设计规范**：暖砂·墨玉/token/组件/5 槽导航（战报/统计/导入/成员/设置）/无障碍/响应式 |
| [docs/UI-Design-System-验收报告.md](docs/UI-Design-System-验收报告.md) | Design System Token/组件清单、Preview/测试与使用指南 |

- **禁止读取、参照、对比历史实现**（旧 web / android 仓库、`../coc-tool/`）：代码、类名、包结构、表结构、测试写法、构建脚本一律不参照（PRD 1.3 / 1.4）。
- 唯一例外：历史备份 ZIP 的迁移解析（PRD 第 10 章）——现已实现（见第 3 节）。
- 追溯不到 PRD 的需求，先补文档再写代码；PRD 口径变更，代码与测试必须同批改。

## 3. 当前阶段（v0.13.0-beta.1 预览版，2026-12-06；上一个正式版 v0.11.0）

- **v3.8 / v3.9（2026-11-30，已随 v0.12.0-beta.1 发布）**：上传行溯源长图（FR-7.7，schema v6 的 `recognition_traces` 表）：识别时把实际上传的行条带拼成压缩长图存 `filesDir/traces`，绑定截图批次与战报，预览页 / 详情页可查看；去重改为「OCR 前只剔半行与相邻帧重叠行 → 识别后按名字+名次结构化聚类」（`RowCluster`），修正真机上「0 星·未使用」行被误删的问题；存储策略：删战报连溯源图一起删（v3.9 修订）；新增 FR-11.8 截图保留期清理（已导入批次的截图按 1/3/7/14/30 天或「从不」自动清理，未导入批次永不自动删）。
- **v3.16（2026-12-06，随 v0.13.0-beta.1 发布）**：更新渠道（FR-13.6）：稳定版只检查正式版（`update.json`），预览版检查正式版 + beta（`update-beta.json`）；默认跟随当前安装包，设置页可切换并立即重查；下载中禁止切换；稳定版没有正式版时显示「当前渠道还没有发布版本」。更新源为固定 tag `update` 的 pre-release 资产，避免全是预览版时 `releases/latest` 404。回归锁 RL-19。
- **v3.15（2026-12-06，随 v0.13.0-beta.1 发布）**：应用内更新（FR-13）：设置 → 关于 → 版本行即入口；冷启动自动检查一次 + 手动检查；只比 `versionCode`；用户点按后才下载并做大小 / SHA-256 / 包名 / versionCode 四项校验，任一不符即删包；安装交给系统安装器（`REQUEST_INSTALL_PACKAGES`，绝不静默安装）；「跳过此版本」只压住自动提醒。回归锁 RL-19。
- **v3.14（2026-12-05，已随 v0.12.3-beta.1 发布）**：联赛战报导入修复（FR-1.3 修订）：联赛的第 5 / 第 7 列不是槽位——解析器不再要求「必须留空」，空 / `-1` / `0` 一律视为「没有第二次进攻」，只有第 5 列 1..100 或第 7 列 1..50 才拒绝；`CsvImportParser.detectType` 同步不再把 `-1` / 列缺失当成「有第二次进攻」（`0` 两边都说得通，交回用户当前类型）。旧口径与两条通道的实际产物冲突（OCR 对缺失第 2 刀写 `-1`、外部 AI 按「未进攻填 0」写 `0`），联赛 CSV 因此 100% 被整份拒绝。
- **v3.13（2026-12-03，已随 v0.12.2-beta.1 发布）**：截图识别缺行 / 重复行修复（FR-7.7 修订）：`RowCluster` 加「名次都读到却不同 → 必为两条不同行」硬约束（0 星行无星数区分度，旧两票规则会把两人并成一条）；`RowOverlapDedupe` 由按距离贪心配对改为「对角线一致」配对（交叉配对会吃掉一帧的真实行）；同名成员名次都有效且不同判为两位；`Geometry.cropRegion` 下边界补到浅色面板底、`panelBounds` 失败时退回面板自身左右边界而非硬编码 `X_LEFT`；缺行改为独立 `CocOcr.MissingRowsException`，界面只说「缺几行、补哪一屏」，帧明细只进 logcat。真机 9 组素材整批回归 35/45/35/35/30/25/35/35/50 行全部吻合。
- **v3.10（2026-12-02，已随 v0.12.1-beta.1 发布）**：行条带请求改为并发（`OcrBatch`，上限 12，结果按提交顺序收集），识别耗时从约一分钟降到 8–10 秒；OCR 前只剔相邻帧重叠行；名字读错时改用数字字段判重；总星数改由模型读数（删除本地 CNN 数星）；移除 DeepSeek 兜底引擎（FR-7.4 已移除，识别只有百炼 qwen3.5-ocr 单引擎）。
- **v0.11.0（2026-11-19）**：UI v3.0–v3.3「暖砂·墨玉」；截图在线识别以 `ocr-kit` 恢复（本地裁剪 → 云端 OCR 文本，DashScope Qwen，Key 自填、只上传裁剪图）；截屏通知 / 批次 1:1 回程；成员详情二级页；schema v3；成员 / 战报详情进页性能修复。**阶段九的「移除 OCR」说明已失效，仅作历史。**
- **v3.7（2026-11-23，已随 v0.12.0-beta.1 发布）**：允许成员同名、取消自动编号（DB v5）；战报/花名册按 occurrence 匹配，新增「疑似旧成员回归」pending 与「绑定旧成员/作为新成员」切换；同名合并按同场是否重叠判断；花名册 OCR 改为整行视觉指纹（联赛+大本+名字+职位）区分同名与跨帧重复。PRD 4.6.4 / [实施方案](docs/花名册同名成员-实施方案-v3.7.md)。
- **v3.6（2026-11-22，已随 v0.12.0-beta.1 发布）**：花名册截图识别（FR-6.11）接入批量更新——图库 ROSTER 批次 → 逐行 qwen 识别 → 名字主键 + 行 dHash 去重 → 既有差异预览 / 自动备份 / 硬替换；只上传行图，仅 DashScope Key。
- **阶段九（2026-11-15，历史）**：按用户决定**整体移除全部云端 OCR 与本地识别内核** —— 删除 `data/cloud`、`domain/cloud`、`domain/ocr`、`domain/imaging`、`feature/cloudsettings`、`feature/imports/cloud`、`feature/roster/cloud`，以及 ONNX 数星模型及其依赖；设置页「云端识别」分组与二级页、API Key 配置、`/v1/tools/ocr` 调用、识别进度与耗时、上传隐私确认、识别上限、花名册截图云识别一并删除。**保留**：粘贴 CSV（剪贴板 / `.csv` 文件）、解析预览保存、提示词复制与分享注入、截图图库与悬浮球截屏、备份、统计、导出、分享月报。当时版本曾**完全离线**（不申请 `INTERNET`）；v0.11.0 已恢复可选的在线识别。变更记录见 PRD v3.5 附录 E；阶段八报告仅作历史记录。
- **已实现（阶段一 + 阶段二 M1）**：Gradle KTS 单 module、Hilt、Material 3 主题、类型安全导航、领域模型与纯规则、Room（阶段一 5 张表，schema v6 共 8 张）+ 约束/迁移、Repository 事务；**M1 2A**：CSV 导入（清障/列序守卫/`-1`/身份三档/预览/单事务保存）、战报列表（类型+任意月份筛选/空态/删除撤销）、详情（6.3 统计/成员表/本场改名/编辑进攻/身份纠正/空刀）、提示词；**M1 2B 备份**：ZIP 导出（冻结列序/meta/logicalHash）、防御式读取、两段式导入预览与四步匹配、幂等导入、冲突默认保留本机/逐条采用备份、导入前自动备份保留 5 份、清空后导入；全量单测 + 真机 M1 出口验收；**M2**：统计三视图（总览/成员数据/预警）、五类空态、待确认身份提示、联赛赛季（Hero/场次/轮换）、共享 MonthPicker、20 场手算 fixture；全量单测 + 真机统计/赛季数字核对 + FR-1.7 重复导入提示；**M3**：花名册 CRUD/移出撤销/成员详情/批量硬替换、全局改名/合并、身份管理页、schema v2；全量单测 + 真机验证；**M4**：云端截图识别（多供应商 / 模型发现 / 加密 Key / 相册多选 → CSV → 既有预览与保存）——**该能力已于 v3.4 整体移除，v3.5 起以 `ocr-kit` 组件恢复在线识别**；**M5**：单场/全量 CSV 导出、14 天备份提醒；**UI 规范补齐**：底部导航 5 槽（战报/统计/导入/成员/设置，v3.3 调整）；**M6-B**：悬浮球（前台服务+悬浮窗+贴边）、滚动截屏（连续多张原图 + 列表区域估步长 + 重叠闭环校正，不拼长图）、截图图库（缩略图/全屏/删除）、「截图工具」独立页（悬浮球/无障碍/图库）；导入页「从截图图库选择」改为整批分享给外部 AI（FileProvider）；**M6 第一批**：使用说明（唯一入口）、数据管理「本机占用」、月度报告 CSV + 系统分享、启动游戏（三渠道探测）、分享截图到外部 AI；**阶段3（截图批次 1:1）**：`war_events.source_batch_id`（schema v3 + UNIQUE 索引）、重复导入拦截、选择器「已导入 · 第 N 场」；**FR-11.6**：战报页「去截屏」权限体检闭环 —— 体检项为悬浮窗 / 无障碍已启用 / 无障碍已连接 / 游戏已安装 / 通知权限，决策收敛到纯函数 `decideCaptureLaunch`（`domain/capture/CaptureLaunchDecision.kt`：下一步动作 + 缺失项 + 文案 key + 工具页高亮项，界面零 if 链）；缺项进「截图工具」页并滚到该项加描边与说明条，齐备时先起悬浮球再拉游戏（两种失败用 Snackbar 区分），`POST_NOTIFICATIONS` 只在首次点击申请（`capture_notification_prompted` 落 DataStore），被拒走工具页兜底卡；**FR-11.7**：截屏完成通知（`capture_done` 频道，点击直达导入页并预选批次；Android 13+ 无通知权限时截图工具页给「最近一批 · 去导入」兜底横幅）；**N-05**：成员详情升二级页（月表现可前后翻月 + 逐场记录与每刀 + 页内改职位 / 移出）；全量单测（真机：CSV/BOM/单场复制/提醒、截屏通知 → 导入回程、FR-11.6 体检 → 高亮引导 → 起悬浮球 + 拉游戏）。
- **未实现（不要假装存在，也不要提前写）**：FR-10.1 多主题（实际只有浅 / 深 / 跟随）、FR-10.2 显示密度、FR-10.4 独立关于页——三条 P2 属 M7 未做项；**FR-13 强制更新（`minSupportedVersionCode`）本期恒为 null**。除这些外无排期中能力。
- **阶段八（本地识别内核，已整体移除）**：该阶段曾把战报截图通道改为「像素投影裁剪 → 本地 ONNX 数星 → DeepSeek `/v1/tools/ocr` 读文本 → 解析」，全字段验收 35/35；**2026-11-15 按用户决定连同云端 OCR 一并删除**（`domain/imaging`、`domain/ocr`、ONNX 模型与依赖均不再存在），报告见 `docs/阶段八-本地识别内核-开发报告.md`（仅历史记录）。
- **历史数据迁移**（PRD 第 10 章）**已实现**：读旧 `formatVersion 3` 备份，联赛轮次按创建时间重排、场内排名按行序重排、异常场整场跳过并先让用户确认（`domain/backup/BackupNormalizer.kt`、`BackupReader.kt`，测试 `BackupSkipAnomalyTest` / `HistoricalZipProbeTest`）。

## 4. 包结构与依赖方向（单 module，按包分层）

```text
app/src/main/java/com/cocwar/next/
├── app/                       # WarToolApplication / MainActivity / 导航图
├── core/
│   ├── database/              # WarToolDatabase / 迁移 / 约束触发器 / DI Module
│   ├── platform/              # 启动游戏 / 系统分享 / 悬浮球 / 无障碍截屏 / 截图图库
│   ├── datastore/             # 主题偏好（Preferences DataStore）
│   └── ui/                    # Theme / Color / Type / 基础组件
├── data/
│   ├── local/entity|dao/      # 5 张业务表 + member_operations + screenshot_batches + recognition_traces（schema v6，共 8 张表）与 DAO
│   ├── mapper/                # Entity ↔ Domain
│   ├── storage/               # 本机占用（数据库/备份/截图体积）实现
│   └── repository/            # Repository 实现（事务在此）
├── domain/
│   ├── model/                 # 纯 Kotlin 领域模型 + 枚举 + 读模型
│   ├── repository/            # Repository 接口（纯 Kotlin）
│   ├── guide/                 # 使用说明内容（纯，与界面分离）
│   ├── export/                # M5 11 列 CSV 格式化 + 备份提醒策略（纯）
│   ├── rule/                  # 纯函数业务规则（4.6 / 4.7 / 6.3 / 6.7 / 6.10 / 6.12）
│   ├── roster/                # 花名册排序/加人/批量解析与差异计划（纯）
│   ├── identity/              # 改名/合并校验与合并建议（纯）
│   ├── imports/               # ImportDraft 契约 + parse/identity/prompt 纯实现
│   ├── usecase/               # 跨仓库用例编排（目前仅 stats）
│   ├── storage/               # 本机占用读模型（StorageInfo）
│   └── backup/                # 备份行模型/仓库契约 + CSV/meta/hash/ZIP 纯编解码
└── feature/
    ├── dataoverview/  settings/
    ├── imports/               # 导入 → 预览 → 身份三分支 → 保存
    ├── eventlist/             # 战报列表 / 筛选 / 删除撤销 / 联赛赛季入口
    ├── eventdetail/           # 详情 / 统计 / 改名 / 编辑进攻 / 身份纠正
    ├── backup/                # 数据管理：导出 / 导入预览 / 冲突选择 / 清空后导入
    ├── stats/                 # 统计三视图 / 空态 / 待确认提示
    ├── season/                # 联赛赛季：Hero / 场次总览 / 成员轮换
    ├── roster/                # 花名册：列表/加人/改职位/移出撤销/详情/批量更新
    ├── identity/              # 身份管理：待确认/合并建议/操作记录/改名合并
    ├── guide/                  # 使用说明（唯一入口）
    ├── gallery/               # 截图图库（缩略图 / 全屏 / 删除）
    └── update/                # 应用内更新（版本行 / 更新弹窗 / 进度，FR-13）
```

- 依赖方向：`feature(ui) → domain ← data`；UI → ViewModel → Repository → DAO。
- **`domain` 纯 Kotlin**：不依赖 Android SDK、`data`、`ui`，可 100% JVM 单测。
- **禁止 UI / Composable 直接碰 DAO**；DAO 只允许被 Repository 使用。
- 跨层传领域模型，不把 Room Entity 泄露到 UI。

## 5. UI 开发规范（强制）

- 新页面/新组件先读 [UI-DESIGN-SPEC](docs/UI-DESIGN-SPEC.md) 与 [Design System 验收报告](docs/UI-Design-System-验收报告.md)。
- **颜色/字号/圆角/间距只取 Token**：`MaterialTheme.colorScheme`、`LocalCocWarColors`、`MaterialTheme.typography`、`CocWarNumericStyles`、`LocalSpacing`、`LocalCocWarSizes`、`LocalCocWarShapes`；禁止在页面/组件写十六进制色值、`fontSize`、`RoundedCornerShape(x.dp)`。
- **优先复用公共组件**（`core/ui/components/`，清单以 UI-DESIGN-SPEC §8 为准）：AppTopBar / AppBottomBar / SectionCard / InsetContainer / SectionDivider / PrimaryButton / SecondaryButton / StatusChip / SectionHeader / StatItem / StarRating / EmptyState / LoadingState / ErrorState / ConfirmDialog / MonthPickerDialog。需要新增组件时先判断复用价值，并补浅/深 Preview + 测试。
- **v3.3 视觉铁律**：卡片最多两层（`SectionCard` → `InsetContainer`，禁止 Card 套 Card）；页面底暖砂 `background`、内容卡 `surface`；主操作墨玉 `secondary`，二级页用 `PrimaryButtonTone.Tonal`；底部导航 5 槽且中心为导入动作。
- 每个页面必须同时检查浅色与深色；空/加载/错误状态用统一组件；危险操作用 `ConfirmDialog` 并写明影响范围。
- 数字用 `CocWarNumericStyles`（等宽）；星数用 `StarRating` 并标注「有效贡献 / 原始攻击星数」口径。
- Preview：组件至少浅/深各一，页面至少正常/空/异常 + 320dp 小屏；真机可启动 debug `DesignSystemGalleryActivity` 自检。
- 页面边距用 `pageHorizontalPadding(screenWidthDp)`；320dp 不得横向溢出。

## 6. 构建与测试

```bash
# WSL / Linux
scripts/gradlew.sh :app:assembleDebug        # 构建 Debug APK
scripts/gradlew.sh :app:testDebugUnitTest    # JVM 单测 + Robolectric 数据库测试
```

```powershell
# Windows（PowerShell 7）
pwsh -NoProfile -File scripts\gradlew.ps1 :app:assembleDebug        # 构建 Debug APK
pwsh -NoProfile -File scripts\gradlew.ps1 :app:testDebugUnitTest    # JVM 单测 + Robolectric 数据库测试
```

- 本地统一入口：WSL / Linux 用 `scripts/gradlew.sh`，Windows 用 `scripts/gradlew.ps1`；两者都固定 JDK 21 / Android SDK，并串行化构建（flock / 独占锁文件），避免并发 Gradle/Kotlin daemon 抢内存。
- **Windows 平台差异**：仅 1 条用例（`OverlayAndCaptureTest` 的 FileProvider 授权路径）在 Windows 按平台跳过（JUnit skipped，不是失败）——`androidx FileProvider` 用「根目录 + `/`」做前缀匹配，Windows 的 `\` 匹配不上；守卫见 `app/src/test/java/com/cocwar/next/support/PosixFileSemantics.kt`，Linux / CI 全量执行。
- **DataStore 与落盘语义**：`androidx.datastore` 已升 **1.3.0**（`FileMoves` 在 `SDK_INT >= 26` 才用 `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`）；持久化相关测试改跑 Robolectric `sdk = 35`，与真机同一条路径。纯 JVM 单测里 `Build.VERSION.SDK_INT = 0` 会落回 legacy `File.renameTo`，NTFS 上不能覆盖已有文件。
- CI（`.github/workflows/android.yml`）使用 `./gradlew assembleDebug testDebugUnitTest --no-daemon --stacktrace`。
- **Release 包**：`:app:assembleRelease` 读仓库根 `keystore.properties`（不入库；缺失则产出未签名包，CI 不受影响），输出 `app/build/outputs/apk/release/app-release.apk` + `mapping.txt`；签名密钥与口令必须另行备份，丢失后已装用户只能卸载重装。
- 首次构建需联网下载依赖（Gradle / Maven）；**App 默认离线**：不配置识别 Key 时无网络请求；只有用户主动使用「在 App 内识别」时才联网，且只上传裁剪图（分享截图走系统 `ACTION_SEND`）。

## 7. 硬性红线（违反即失败）

| 红线           | 要求                                                                                                 |
| -------------- | ---------------------------------------------------------------------------------------------------- |
| 默认离线/两条导入 | `INTERNET` 仅用于用户主动的截图识别（只上传裁剪图）与应用内更新检查（FR-13：只访问 Releases 的清单 `update.json` / `update-beta.json` 与 APK，禁静默下载/静默安装）；导入只有「粘贴 CSV」与「截图识别」；「截图识别」内部两条路径并存——App 内在线识别（只上传裁剪图）与分享截图给外部 AI（FR-11.4，走系统 `ACTION_SEND`，App 不联网）；禁止后台/自动上传、遥测、静默下载 |
| 无破坏性迁移   | 不写 `fallbackToDestructiveMigration`；每次改 schema 必须加 Migration + 迁移测试                     |
| 成员按身份聚合 | 统计与身份一律按 `memberId` 聚合，不按名字；同名编号只是本场展示（PRD 4.6）                          |
| 星数用有效贡献 | 只用 `WarMember.totalStars` / Σ 有效贡献；**禁止** `Σ rawStars`（PRD 4.7 / 6.12）                    |