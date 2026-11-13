# CLAUDE.md — COC 战报工具 · AI Agent 入口

> 本文件面向在本仓库工作的 AI 编码工具（Claude 等）。**动手前先读完本文件与唯一需求来源。**

## 1. 项目一句话

COC 战报工具 Android 端重写：**单部落、单人使用、默认离线**的部落冲突战报记录与统计工具（可选云端 OCR 需用户主动配置；用户已批准的 M4 变更）。Room 是唯一数据权威，ZIP 备份是唯一后路（PRD 1.1 D1–D3）。

## 2. 唯一需求来源（不得替代）

| 文档                                                                  | 作用                                                                          |
| --------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| [docs/PRD-COC-战报工具-Android重写.md](docs/PRD-COC-战报工具-Android重写.md) **v3.2** | **唯一需求来源**。任何实现决策都必须能追溯到本文某一章 |
| [docs/需求追踪矩阵.md](docs/需求追踪矩阵.md)                          | FR 编号 / 优先级 / 里程碑 / 验收方式 / 回归锁对照；条数以该文件为准            |
| [docs/RULES.md](docs/RULES.md)                                        | 统计口径实现期唯一权威（PRD 第 6 章同步）                                     |
| [docs/阶段二-开发报告.md](docs/阶段二-开发报告.md)                    | 当前阶段范围、M1 出口验收与真机证据                                          |
| [docs/UI-DESIGN-SPEC.md](docs/UI-DESIGN-SPEC.md) **v2.3** | **UI 设计规范**：中性白主题/token/组件/5 槽导航/无障碍/响应式 |
| [docs/UI-Design-System-验收报告.md](docs/UI-Design-System-验收报告.md) | Design System Token/组件清单、Preview/测试与使用指南 |

- **禁止读取、参照、对比历史实现**（旧 web / android 仓库、`../coc-tool/`）：代码、类名、包结构、表结构、测试写法、构建脚本一律不参照（PRD 1.3 / 1.4）。
- 唯一例外：历史备份 ZIP 的迁移解析（PRD 第 10 章）——现已实现（见第 3 节）。
- 追溯不到 PRD 的需求，先补文档再写代码；PRD 口径变更，代码与测试必须同批改。

## 3. 当前阶段（M6 原生能力 / M6-B 已完成）

- **已实现（阶段一 + 阶段二 M1）**：Gradle KTS 单 module、Hilt、Material 3 主题、类型安全导航、领域模型与纯规则、Room 5 张表 + 约束/迁移、Repository 事务；**M1 2A**：CSV 导入（清障/列序守卫/`-1`/身份三档/预览/单事务保存）、战报列表（类型+任意月份筛选/空态/删除撤销）、详情（6.3 统计/成员表/本场改名/编辑进攻/身份纠正/空刀）、提示词；**M1 2B 备份**：ZIP 导出（冻结列序/meta/logicalHash）、防御式读取、两段式导入预览与四步匹配、幂等导入、冲突默认保留本机/逐条采用备份、导入前自动备份保留 5 份、清空后导入；全量 521 单测 + 真机 M1 出口验收；**M2**：统计三视图（总览/成员数据/预警）、五类空态、待确认身份提示、联赛赛季（Hero/场次/轮换）、共享 MonthPicker、20 场手算 fixture；全量 689 单测 + 真机统计/赛季数字核对 + FR-1.7 重复导入提示；**M3**：花名册 CRUD/移出撤销/成员详情/批量硬替换、全局改名/合并、身份管理页、schema v2；全量 916 单测 + 真机验证；**M4**：可选云端 OCR（OpenAI Chat/Responses、Anthropic Messages）、模型发现/兜底/手动、DeepSeek 思考强度、可编辑提示词、自动裁剪、加密 Key、相册多选→CSV→既有预览/保存；全量 1127 单测 + 真机 DeepSeek 7 图端到端；花名册截图云识别 → 批量更新已真机验证；**M5**：单场/全量 CSV 导出、14 天备份提醒；**UI 规范补齐**：底部导航 5 槽（首页/战报/导入/成员/更多）、OCR 原图对照校验；**M6-B**：悬浮球（前台服务+悬浮窗+贴边）、滚动截屏（连续多张原图 + 列表区域估步长 + 重叠闭环校正，不拼长图）、截图图库（缩略图/全屏/删除）、「截图工具」独立页（悬浮球/无障碍/图库）；导入页「从截图图库选择」送云端识别（FileProvider）；**M6 第一批**：使用说明（唯一入口）、数据管理「本机占用」、月度报告 CSV + 系统分享、启动游戏（三渠道探测）、分享截图到外部 AI；全量 1469 单测（真机：CSV/BOM/单场复制/提醒、花名册云识别→应用均通过）。
- **未实现（不要假装存在，也不要提前写）**：本地离线 OCR（M4 原方案）。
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
│   ├── local/entity|dao/      # 5 张业务表 + member_operations（v2）与 DAO
│   ├── cloud/                 # HTTP/三协议/模型发现/加密 Key/配置（M4）
│   ├── mapper/                # Entity ↔ Domain
│   ├── storage/               # 本机占用（数据库/备份/截图体积）实现
│   └── repository/            # Repository 实现（事务在此）
├── domain/
│   ├── model/                 # 纯 Kotlin 领域模型 + 枚举 + 读模型
│   ├── repository/            # Repository 接口（纯 Kotlin）
│   ├── cloud/                 # 云端 OCR 契约/提示词/响应解析/CSV（纯）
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
    ├── home/  settings/
    ├── imports/               # 导入 → 预览 → 身份三分支 → 保存
    ├── eventlist/             # 战报列表 / 筛选 / 删除撤销 / 联赛赛季入口
    ├── eventdetail/           # 详情 / 统计 / 改名 / 编辑进攻 / 身份纠正
    ├── backup/                # 数据管理：导出 / 导入预览 / 冲突选择 / 清空后导入
    ├── stats/                 # 统计三视图 / 空态 / 待确认提示
    ├── season/                # 联赛赛季：Hero / 场次总览 / 成员轮换
    ├── roster/                # 花名册：列表/加人/改职位/移出撤销/详情/批量更新
    ├── identity/              # 身份管理：待确认/合并建议/操作记录/改名合并
    ├── guide/                  # 使用说明（唯一入口）
    ├── cloudsettings/         # 云端 OCR 供应商/模型/提示词/裁剪配置
    ├── gallery/               # 截图图库（缩略图 / 全屏 / 删除）
    ├── roster/cloud/          # 花名册截图云识别 → 批量更新
    └── imports/cloud/         # 云端截图识别 → CSV → 既有预览
```

- 依赖方向：`feature(ui) → domain ← data`；UI → ViewModel → Repository → DAO。
- **`domain` 纯 Kotlin**：不依赖 Android SDK、`data`、`ui`，可 100% JVM 单测。
- **禁止 UI / Composable 直接碰 DAO**；DAO 只允许被 Repository 使用。
- 跨层传领域模型，不把 Room Entity 泄露到 UI。

## 5. UI 开发规范（强制）

- 新页面/新组件先读 [UI-DESIGN-SPEC](docs/UI-DESIGN-SPEC.md) 与 [Design System 验收报告](docs/UI-Design-System-验收报告.md)。
- **颜色/字号/圆角/间距只取 Token**：`MaterialTheme.colorScheme`、`LocalCocWarColors`、`MaterialTheme.typography`、`CocWarNumericStyles`、`LocalSpacing`、`LocalCocWarSizes`、`LocalCocWarShapes`；禁止在页面/组件写十六进制色值、`fontSize`、`RoundedCornerShape(x.dp)`。
- **优先复用公共组件**（`core/ui/components/`，清单以 UI-DESIGN-SPEC §8 为准）：AppTopBar / AppBottomBar / SectionCard / InsetContainer / SectionDivider / PrimaryButton / SecondaryButton / StatusChip / SectionHeader / StatItem / StarRating / EmptyState / LoadingState / ErrorState / ConfirmDialog / MonthPickerDialog。需要新增组件时先判断复用价值，并补浅/深 Preview + 测试。
- **v2.0 视觉铁律**：卡片最多两层（`SectionCard` → `InsetContainer`，禁止 Card 套 Card）；页面底用 `background`、内容卡用 `surface`；主色墨黑、唯一强调色是 `accent`；底部导航 5 槽且中心为导入动作。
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
- 首次构建需联网下载依赖（Gradle / Maven）；App 默认离线，仅用户主动使用云端 OCR 时发起 HTTPS 请求。

## 7. 硬性红线（违反即失败）

| 红线           | 要求                                                                                                 |
| -------------- | ---------------------------------------------------------------------------------------------------- |
| 默认离线/可选云 | 默认离线；仅用户主动使用云端 OCR 时 HTTPS 请求；禁止后台/自动上传、遥测、静默下载模型 |
| 无破坏性迁移   | 不写 `fallbackToDestructiveMigration`；每次改 schema 必须加 Migration + 迁移测试                     |
| 成员按身份聚合 | 统计与身份一律按 `memberId` 聚合，不按名字；同名编号只是本场展示（PRD 4.6）                          |
| 星数用有效贡献 | 只用 `WarMember.totalStars` / Σ 有效贡献；**禁止** `Σ rawStars`（PRD 4.7 / 6.12）                    |
| 月份固定 UTC+8 | 不读设备时区；联赛按自然月归档，不得出现赛季窗口 / 开始日推算（PRD 6.10 / 4.3.1）                    |
| 事务           | 所有多表写入必须在一个数据库事务内，失败整体回滚                                                     |
| 文件规模       | 单文件 ≤ 400 行（Compose 屏幕 ≤ 500，超出必须拆子组件）                                              |
| UI Token       | feature 层禁止 `RoundedCornerShape(N.dp)` / `fontSize` / `Color(0x…)` / 裸 `TopAppBar`；`DesignTokenGuardTest` 守护 |
| 无遗留         | 不留 `TODO` / `NotImplementedError` / 注释掉的死代码                                                 |
| 依赖           | 不新增第三方依赖；版本集中 `gradle/libs.versions.toml`                                                |
| 口径变更       | 必须同时改 PRD 第 6 章、`docs/RULES.md` 与测试（PRD 2.4 / 8.4）                                      |
| 产品边界       | 单人、单部落、无账号、无同步、无分享链接；默认离线，云端 OCR 仅用户主动使用 |

## 8. 约定与文档索引

- 界面用词以 PRD 附录 A 为准（战报 / 出刀 / 空刀 / 花名册 / 在册 / 职位 / 第 N 场 / 入册时间…）。
- 时间用 `java.time` 显式时区；月份窗口走 `MonthWindow` 纯函数，不读设备时区。
- 测试：JUnit4 + Robolectric（真 SQLite）+ Turbine（Flow）；期望值只能来自 PRD 公式与固定 fixture，**不来自历史产品**。
- 文档索引：PRD、需求追踪矩阵、`docs/RULES.md`、阶段二开发报告、[M2 开发报告](docs/阶段三-M2-开发报告.md)、[M3 开发报告](docs/阶段四-M3-开发报告.md)、[M4 开发报告](docs/阶段五-M4-云端OCR-开发报告.md)、[M5 开发报告](docs/阶段六-M5-数据管理-开发报告.md)、[M6 开发报告](docs/阶段七-M6-原生能力-开发报告.md)、[UI-DESIGN-SPEC](docs/UI-DESIGN-SPEC.md)、[Design System 验收报告](docs/UI-Design-System-验收报告.md)、[README](README.md)。
- 提交前自检：构建 / 测试通过、无红线违反、口径文档已同步。
