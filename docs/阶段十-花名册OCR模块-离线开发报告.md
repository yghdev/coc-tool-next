# 阶段十 · 花名册 OCR 模块（离线部分）开发报告

| 项目 | 内容 |
| ---- | ---- |
| 日期 | 2026-11-20 |
| 范围 | `ocr-kit/roster` 新模块 + `jvm` CLI；**不含联网 OCR、不含 App 接入** |
| 状态 | 离线部分完成（当时）；联网网关后已接入（`RosterOcrEngine`，DashScope qwen3.5-ocr），并随 v0.12.0-beta.1 发布 |
| 构建 | `:roster:test :jvm:test` **BUILD SUCCESSFUL**（11 个 roster 测试 + 9 组 core 对齐测试全绿） |

## 1. 做了什么

新增独立模块 `ocr-kit/roster`（纯 Kotlin/JVM，依赖 `:core`），把花名册截图的**裁剪、拼接、解析、合并、真值对比**全部做成可离线调试的链路；联网 OCR 通过 `RosterOcrGateway` 接口留缝，当前提供：

- `PendingRosterOcrGateway`：占位实现，明确报「联网 OCR 尚未接入」，不伪造结果；
- `DirectoryRosterOcrGateway`：读取 `<请求 id>.txt` 的离线文本，用来跑通端到端；
- `CachingRosterOcrGateway`：按 PNG SHA-256 + 请求 id 缓存文本，接在线引擎后重复调试不重复计费。

## 2. 三条流水线

| 流水线 | 做法 | 请求数 |
| ---- | ---- | ---- |
| A `FULL_PANEL` | 整段面板裁剪（名次 + 名字 + 职位）一次 OCR | 每帧 1 次（9 帧 = 9 次） |
| B `NAME_CELL` | 每行「名次条 + 名字条」组合成一个格子，逐格 OCR | 每行 1 次（9×6 = 54 次） |
| C `NAME_SHEET` | 所有格子拼成 M×N 网格（默认 6 列、2x），一次 OCR | 整批 1 次 |

关键实现：

- `RosterGeometry`：复用 ocr-kit `Geometry.panelBox`；用左侧绿色名次徽章定位行；用首帧校准行模板（同一批截图行高/行位置固定），整批复用，避免逐帧抖动。
- `RosterImages.montage`：自绘白底 + 灰色网格线，单元格顺序固定；解析按「行列 → (帧, 行号)」映射，不依赖 OCR 返回坐标。
- `RosterText`：HTML 表格（Qwen table_parsing 输出）与纯文本两套解析；支持 `1.`、`14` 等名次格；职位词白名单（首领/副首领/长老/长者/成员/leader/coLeader/elder/member）。
- `RosterMerge`：按名次跨帧去重，取众数。
- `RosterReport`：对 `Material/Roster/Roster.csv` 输出名字 strict / 归一化 / 职位三项准确率与逐行 diff。

## 3. 验证结果

### 3.1 真机截图离线裁剪

- 9 张 2388×1080 花名册截图：每帧稳定识别 6 行（首帧面板 `(436,25,1952,1033)`）。
- C 路线生成 54 格、6 列 × 9 行网格，样张中名次、名字、职位/登录状态均清晰可读。
- 全程无网络请求（不传 `--text-dir` 时 CLI 只做裁剪/拼接）。

### 3.2 用 mock OCR 文本跑通端到端（无网络）

用 `Roster.csv` 生成模拟 OCR 文本（A 为每帧 HTML 表格、B 为每格文本、C 为一张 54 格表格），三条流水线结果：

| 流水线 | 输出行数 | 名字 strict | 职位 |
| ---- | ---- | ---- | ---- |
| A | 49 | **49/49** | **49/49** |
| B | 49 | **49/49** | **49/49** |
| C | 49 | **49/49** | **49/49** |

> 这只证明「裁剪/解析/合并/报告」链路正确，**不代表真实 OCR 准确率**；真实准确率要等接入 Qwen/DeepSeek 后按 Gate 0 验收。

### 3.2.1 本地 RapidOCR 探测（非 Gate 0）

另用本机 RapidOCR（离线小模型，不是项目目标引擎）对 B 路线 54 个格子做了实测（2026-11-20 19:00，最新裁剪）：

- 名字 strict **36/54（66.7%）**，归一化后 **43/54（79.6%）**；
- 职位按「空 = 成员」口径基本全对（普通成员在游戏 UI 里不显示职位，OCR 读不到是正常的）；
- 错误集中在形近字/生僻字与长名：`龘城→晶城`、`妄司逸→安司逸`、`孑然一身→子然一身`、`古朴丶城→古朴城`、`泠千泠→冷干冷`、`余味1→余味`、`？？→??`，以及 31 行长名丢字；
- 与 2026-11-15 历史实测（RapidOCR，39/49 = 79.6%）同一量级，说明问题在模型能力，不在当前裁剪链路。

**单名字逐个识别对比（同一批 54 行，只裁名字行、不带名次徽章）**：

| 方案 | 名字 strict | 名字归一化 |
| ---- | ---- | ---- |
| B 路线整格（名次条 + 名字条） | **36/54（66.7%）** | **43/54（79.6%）** |
| 单名字 1x | 30/54（55.6%） | 35/54（64.8%） |
| 单名字 2x | 31/54（57.4%） | 37/54（68.5%） |
| 单名字 4x | 30/54（55.6%） | 36/54（66.7%） |

结论：对本地 RapidOCR 来说，**逐个名字反而更差**——名字区域太小、又丢了名次行锚点；保留整行（名次 + 名字 + 职位）上下文反而更稳。这个结论不一定适用于 VLM（Qwen/DeepSeek），接入真实引擎后可以再对比一次。

**放大 / 白边 / 锐化 / 对比度预处理对比（同一批 54 行）**：

| 输入 | 预处理 | 名字 strict | 名字归一化 |
| ---- | ---- | ---- | ---- |
| 单名字 | 2x LANCZOS（基线） | 31/54 | 37/54（68.5%） |
| 单名字 | 4x + 12px 白边 | 31/54 | 36/54（66.7%） |
| 单名字 | 4x + 白边 + 锐化 | 32/54 | 37/54（68.5%） |
| 单名字 | 4x + 白边 + 自动对比度 | 30/54 | 35/54（64.8%） |
| B 路线整格 | 原图（基线） | 36/54 | 42/54（77.8%） |
| B 路线整格 | 4x + 12px 白边 | 35/54 | 42/54（77.8%） |
| B 路线整格 | 4x + 白边 + 锐化 | 34/54 | 42/54（77.8%） |

结论：**放大、白边、锐化、自动对比度都没有把本地 RapidOCR 的归一化准确率提高**（单名字最高仍是 68.5%，整格仍是 77.8%）。历史上「4x + 10px 白边」的提升来自把很小的原始名字列放大；当前裁剪已经保留了整行上下文，再放大只是增加像素，不增加信息。真正的提升杠杆是更强的 VLM、名单匹配和人工确认，不是预处理。

该结果只用于说明「通用小模型不适合做主引擎」，**不作为 Gate 0 依据**；正式准确率仍以 Qwen3.5-ocr / DeepSeek 为准。

### 3.3 单元测试

`ocr-kit/roster/src/test` 共 11 个用例：文本解析（单格/整段 HTML/网格/职位归一化/脏行）、跨帧合并、真值对比、绿色行定位、B 路线每格一请求。

## 4. 用法

```text
jvm.bat roster --pipeline a|b|c --out <dir> [--truth <csv>] [--text-dir <dir>] \
               [--montage <png>] [--scale 2] [--columns 6] <图片...>
```

- 不传 `--text-dir`：输出 `<out>/requests/*.png` 与 `montage.png`，提示联网 OCR 未接入。
- 传 `--text-dir`：读取 `<请求 id>.txt`，输出 `out.csv`（名字,职位）与 `report.md`。

## 5. 没做什么（后续）

1. 联网 OCR 实现（`RosterOcrGateway` 的 Qwen/DeepSeek 适配）——需要 Key 与用户授权后再跑真实准确率。
2. App 接入（`:app` 依赖 `:roster`、`RosterRecognitionController`、批量更新弹层）。
3. PRD / 追踪矩阵 / UI 规范更新（按项目红线，接入前先补 PRD v3.6）。
4. 真实 OCR 的 Gate 0 验收（名字 ≥40/49、职位 ≥48/49）。

## 6. 新增文件

```text
ocr-kit/roster/build.gradle.kts
ocr-kit/roster/src/main/kotlin/cococr/roster/RosterModels.kt
ocr-kit/roster/src/main/kotlin/cococr/roster/RosterImage.kt
ocr-kit/roster/src/main/kotlin/cococr/roster/RosterGeometry.kt
ocr-kit/roster/src/main/kotlin/cococr/roster/RosterText.kt
ocr-kit/roster/src/main/kotlin/cococr/roster/RosterMerge.kt
ocr-kit/roster/src/main/kotlin/cococr/roster/RosterGateway.kt
ocr-kit/roster/src/main/kotlin/cococr/roster/RosterPipeline.kt
ocr-kit/roster/src/main/kotlin/cococr/roster/RosterReport.kt
ocr-kit/roster/src/test/kotlin/cococr/roster/*.kt（5 个测试文件）
ocr-kit/jvm/src/main/kotlin/cococr/jvm/RosterCli.kt
```

修改：`ocr-kit/settings.gradle.kts`（include :roster）、`ocr-kit/jvm/build.gradle.kts`（依赖 :roster）、`ocr-kit/jvm/.../Main.kt`（roster 分发 + PngEncoderJvm 兼容内存位图）。
