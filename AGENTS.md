# AGENTS.md — COC 战报工具 · 多 AI 工具入口

> 面向 Codex / Cursor / 其他 AI 编码 Agent 的等价入口（与 `CLAUDE.md` 内容对应、各自独立可读）。
> 在本仓库改任何代码之前：先读第 2 节的唯一需求来源，再读第 6 节的硬性红线。

## 1. 项目定位

- 产品：**COC 战报工具 · Android 端重写**，当前版本 `0.10.2`。
- 边界：**单部落、单人使用、默认离线**；无账号、无同步、无分享链接。可选云端 OCR 仅在用户主动配置 Key 并确认后使用（用户已批准的 M4 变更）。
- 数据：Room 是唯一权威（v2：5 张业务表 + 本地操作记录表），明文 ZIP 备份是唯一后路；所有写入一次事务完成。

## 2. 唯一需求来源

| 文档 | 作用 |
| ---- | ---- |
| [PRD v3.2](docs/PRD-COC-战报工具-Android重写.md) | **唯一需求来源**；所有实现必须可追溯到某一章 |
| [需求追踪矩阵](docs/需求追踪矩阵.md) | FR 编号 / 优先级 / 里程碑 / 验收方式 / 回归锁记录；条数以该文件为准 |
| [统计口径 RULES](docs/RULES.md) | 实现期统计口径权威（PRD 第 6 章同步） |
| [阶段二开发报告](docs/阶段二-开发报告.md) | 当前阶段范围、M1 出口验收与真机证据 |
| [UI-DESIGN-SPEC](docs/UI-DESIGN-SPEC.md) **v2.3** | **UI 设计规范**：中性白主题、token、组件（最多两层卡片）、5 槽导航、无障碍 |
| [Design System 验收报告](docs/UI-Design-System-验收报告.md) | Token/组件清单、Preview/测试与使用指南 |

- **禁止读取、参照、对比历史实现**（旧 web / android 仓库、`../coc-tool/`）：代码、类名、包结构、表结构、依赖、测试写法、构建与发布脚本全部不参照（PRD 1.3 / 1.4）。
- 唯一例外是历史备份 ZIP 的迁移解析（PRD 第 10 章），现已实现（见第 3 节）。
- 需求追溯不到 PRD 的，**先补文档再写代码**；PRD 口径变更时，代码、`docs/RULES.md`、测试必须同批修改。

## 3. 阶段与范围（当前：M6 原生能力 / M6-B 已完成）

- **已实现（阶段一 + 阶段二 M1）**：工程骨架与基础架构；M1 2A 的 CSV 导入（清障/列序守卫/`-1`/身份三档/预览/单事务保存）、战报列表（筛选/空态/删除撤销）、详情（统计/成员表/改名/编辑进攻/身份纠正/空刀）、提示词；M1 2B 的 ZIP 备份导出/导入（四步匹配/幂等/冲突保留本机/采用备份）、导入前自动备份（5 份）、清空后导入；全量 521 单测 + 真机 M1 出口验收；**M2**：统计三视图（总览/成员数据/预警）、五类空态、待确认身份提示、联赛赛季（Hero/场次/轮换）、共享 MonthPicker、20 场手算 fixture；全量 689 单测 + 真机统计/赛季数字核对 + FR-1.7 重复导入提示；**M3**：花名册 CRUD/移出撤销/成员详情/批量硬替换、全局改名/合并、身份管理页、schema v2；全量 916 单测 + 真机验证；**M4**：可选云端 OCR（OpenAI Chat/Responses、Anthropic Messages）、模型发现/兜底/手动、DeepSeek 思考强度、可编辑提示词、自动裁剪、加密 Key、相册多选→CSV→既有预览/保存；全量 1127 单测 + 真机 DeepSeek 7 图端到端；花名册截图云识别 → 批量更新已真机验证；**M5**：单场/全量 CSV 导出、14 天备份提醒；**UI 规范补齐**：底部导航 5 槽（首页/战报/导入/成员/更多）、OCR 原图对照校验；**M6 第一批**：使用说明（唯一入口）、数据管理「本机占用」、月度报告 CSV + 系统分享、启动游戏（三渠道探测）、分享截图到外部 AI；**M6-B**：悬浮球（前台服务+悬浮窗+贴边）、滚动截屏（连续多张原图 + 列表区域估步长 + 重叠闭环校正，不拼长图）、截图图库（缩略图/全屏/删除）、「截图工具」独立页（悬浮球/无障碍/图库）；导入页「从截图图库选择」送云端识别（FileProvider）；全量 1469 单测（真机：CSV/BOM/单场复制/提醒、花名册云识别→应用均通过）。
- **历史数据迁移**（PRD 第 10 章）已实现：读旧 formatVersion 3 备份，联赛轮次按创建时间重排、场内排名按行序重排、异常场整场跳过并先让用户确认。
- **未实现（不得声称已有，也不得提前实现）**：本地离线 OCR（M4 原方案）。

## 4. 代码结构与依赖方向

```text
app/src/main/java/com/cocwar/next/
├── app/            # Application / MainActivity / 导航图
├── core/           # database（Room + 迁移 + 约束触发器）/ datastore（主题偏好）/
│                   # platform（启动游戏 / 系统分享 / 悬浮球 / 无障碍截屏 / 截图图库）/ ui（主题 + 公共组件）
├── data/           # local(entity,dao) / cloud（M4）/ mapper / repository（实现，事务在此）/ storage（本机占用）
├── domain/         # model / repository（接口）/ rule（纯规则）/ imports（导入）/ backup（备份）
│                   # cloud（云端 OCR 契约）/ export（CSV 导出）/ guide（使用说明）/ identity / roster /
│                   # capture（帧对比纯算法）/ storage（本机占用）/ usecase（跨仓库用例，目前仅 stats）
└── feature/        # home / settings / imports(含 cloud) / eventlist / eventdetail / backup /
                    # stats / season / roster(含 cloud) / identity / guide / cloudsettings / gallery
```

- 分层：`feature(ui) → domain ← data`；UI → ViewModel → Repository → DAO。
- `domain` **纯 Kotlin**：不依赖 Android SDK、`data`、`ui`，可 100% JVM 单测。
- **禁止 UI / Composable 直接碰 DAO**；DAO 只允许被 Repository 使用。
- 单 module，按包分层；不引入多 module、不新增第三方依赖。

## 5. UI 开发规范（强制）

- **视觉基线 = UI-DESIGN-SPEC v2.3**：页面底微灰白 `background`、内容卡纯白 `surface`、主操作墨黑 `primary`、唯一强调色 `accent`（蓝）；**卡片最多两层**（`SectionCard` → `InsetContainer`，禁止 Card 套 Card）；底部导航固定 5 槽（中间是导入动作）。

- 页面/组件只使用 Design Token：`MaterialTheme.colorScheme`、`LocalCocWarColors`、`MaterialTheme.typography`、`CocWarNumericStyles`、`LocalSpacing`、`LocalCocWarSizes`、`LocalCocWarShapes`；禁止硬编码颜色/字号/圆角/间距魔法数。
- 优先复用 `core/ui/components/` 的公共组件（清单见 UI-DESIGN-SPEC §8：`AppTopBar` / `AppBottomBar` / `SectionCard` / `InsetContainer` / `SectionDivider` / 按钮 / `StatusChip` / `SectionHeader` / `StatItem` / `StarRating` / 空加载错误三态 / `ConfirmDialog`）；新增组件需有复用价值，并补浅/深 Preview 与测试。
- 每个页面同时检查浅色/深色、320dp 小屏；空/加载/错误状态用统一组件；危险操作用 `ConfirmDialog` 并写清影响面。
- 数字统一等宽 Token；星数用 `StarRating` 并标注「有效贡献 / 原始攻击星数」口径。
- Preview：组件至少浅/深各一；页面至少正常/空/异常；真机可启动 debug `DesignSystemGalleryActivity`。
- 页面边距用 `pageHorizontalPadding(screenWidthDp)`。

## 6. 构建与测试命令

```bash
# WSL / Linux
scripts/gradlew.sh :app:assembleDebug        # Debug APK
scripts/gradlew.sh :app:testDebugUnitTest    # JVM 单测 + Robolectric 数据库测试
```

```powershell
# Windows（PowerShell 7）
pwsh -NoProfile -File scripts\gradlew.ps1 :app:assembleDebug        # Debug APK
pwsh -NoProfile -File scripts\gradlew.ps1 :app:testDebugUnitTest    # JVM 单测 + Robolectric 数据库测试
```

- 本地统一入口：WSL / Linux 用 `scripts/gradlew.sh`，Windows 用 `scripts/gradlew.ps1`；两者都固定 JDK 21 / Android SDK，并串行化构建（flock / 独占锁文件），避免并发 Gradle / Kotlin daemon 抢内存。
- **Windows 平台差异**：仅 1 条用例（`OverlayAndCaptureTest` 的 FileProvider 授权路径）在 Windows 按平台跳过（JUnit skipped，不是失败）——`androidx FileProvider` 用「根目录 + `/`」做前缀匹配，Windows 的 `\` 匹配不上；守卫见 `app/src/test/java/com/cocwar/next/support/PosixFileSemantics.kt`，Linux / CI 全量执行。
- **DataStore 与落盘语义**：`androidx.datastore` 已升 **1.3.0**（`FileMoves` 在 `SDK_INT >= 26` 才用 `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`）；持久化相关测试改跑 Robolectric `sdk = 35`，与真机同一条路径。纯 JVM 单测里 `Build.VERSION.SDK_INT = 0` 会落回 legacy `File.renameTo`，NTFS 上不能覆盖已有文件。
- CI 使用 `./gradlew assembleDebug testDebugUnitTest --no-daemon --stacktrace`。
- **Release 包**：`:app:assembleRelease` 读仓库根 `keystore.properties`（不入库；文件缺失则产出未签名包，CI 不受影响），输出 `app/build/outputs/apk/release/app-release.apk` + `mapping.txt`；签名密钥与口令必须另行备份，丢失后已装用户只能卸载重装。发版记录见 `docs/发行说明-*.md`。
- 构建期需联网下载依赖；App 默认离线，仅用户主动使用云端 OCR 时发起 HTTPS 请求。

## 7. 硬性红线（违反即失败）

1. **默认离线 / 可选云**：App 默认不联网；仅用户主动使用云端 OCR 时发起 HTTPS（用户自己的 Key）。禁止后台/自动上传、遥测或静默下载模型。
2. **无破坏性迁移**：禁止 `fallbackToDestructiveMigration`；改 schema 必须加 Migration 与迁移测试。
3. **成员按 `memberId` 聚合，不按名字**；同名编号只是本场展示（PRD 4.6）。
4. **星数用有效贡献**：只用 `WarMember.totalStars` / Σ 有效贡献；**禁止 `Σ rawStars`**（PRD 4.7 / 6.12）。
5. **月份固定 UTC+8**，不读设备时区；联赛按自然月归档，无赛季窗口 / 开始日推算（PRD 6.10 / 4.3.1）。
6. **所有多表写入在一个事务内**，失败整体回滚。
7. **单文件 ≤ 400 行**（Compose 屏幕 ≤ 500 且拆子组件）。
8. **不留 `TODO` / `NotImplementedError` / 注释掉的死代码**；UI 必须走 Token（`DesignTokenGuardTest` 守护）。
9. **不新增依赖**，版本集中在 `gradle/libs.versions.toml`。
10. **口径变更**必须同步 PRD 第 6 章 + `docs/RULES.md` + 测试。
11. **产品边界**：单人、单部落、无账号、无同步、无分享链接；默认离线，云端 OCR 仅用户主动使用。

## 8. 约定

- 界面用词以 PRD 附录 A 为准（战报 / 出刀 / 空刀 / 花名册 / 在册 / 职位 / 第 N 场 / 入册时间…）。
- 时间使用 `java.time` 并显式时区；月份窗口只走 `MonthWindow`。
- 测试期望值只能来自 PRD 公式、6.12 手算样例与固定 fixture，**不能来自历史产品**。
- 文档索引：[README](README.md)、[PRD](docs/PRD-COC-战报工具-Android重写.md)、[需求追踪矩阵](docs/需求追踪矩阵.md)、[RULES](docs/RULES.md)、[阶段二开发报告](docs/阶段二-开发报告.md)、[M2 开发报告](docs/阶段三-M2-开发报告.md)、[M3 开发报告](docs/阶段四-M3-开发报告.md)、[M4 开发报告](docs/阶段五-M4-云端OCR-开发报告.md)、[M5 开发报告](docs/阶段六-M5-数据管理-开发报告.md)、[M6 开发报告](docs/阶段七-M6-原生能力-开发报告.md)、[UI-DESIGN-SPEC](docs/UI-DESIGN-SPEC.md)、[Design System 验收报告](docs/UI-Design-System-验收报告.md)。
- 提交前自检：构建与测试通过、无红线违反、口径文档同步。
