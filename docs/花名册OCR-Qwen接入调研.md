# 花名册 OCR · Qwen 云端接入调研

| 项目 | 内容 |
| ---- | ---- |
| 日期 | 2026-11-20 |
| 范围 | 把百炼 qwen3.5-ocr 接入花名册批量更新（仅云端 Qwen；DeepSeek 不接） |
| 结论 | 可行；改动集中在 4 个现有类 + 2 个新类；先补截图选择 UI，再接 OcrEngine |

## 1. 现有代码事实

### 1.1 OCR 引擎层（app）

- `app/src/main/java/com/cocwar/next/core/platform/ocr/OcrEngine.kt`：`@Singleton`，只有 `recognizeWar(frames: List<WarFrame>, roster, ...)`；内部读 `OcrKeyStore` 的 DashScope/DeepSeek Key，构造 `QwenProvider` / `DeepSeekProvider`，调用 `CocOcr.fullScan`。
- `OcrEngineModule.kt`：绑定 `AndroidKeystoreKeyVault`，提供 `AndroidTransport`。
- `OcrKeyStore.kt`：`OcrEngineKind.DASHSCOPE` / `DEEPSEEK` 两把 Key，存 DataStore 密文；设置页已能配置。
- `ocr-kit/core/QwenProvider.kt`：`qwen3.5-ocr` + `ocr_options.task=table_parsing`；返回 HTML 表格；构造参数 `apiKey, model='qwen3.5-ocr', task='table_parsing', transport, maxTokens`。
- `ocr-kit/core/DeepSeekProvider.kt`：`https://api.deepseek.com/v1/tools/ocr`，multipart `purpose=text_recognition`；**保留给战报兜底，花名册不读它**。

### 1.2 花名册批量更新（app）

- `feature/roster/RosterBatchUpdater.kt`：状态机 `open() → onTextChange(rawText) → preview() → apply()`；`open()` 用 `ImportPromptBuilder.rosterPrompt(currentRoster)` 生成提示词。
- `feature/roster/RosterUiState.kt`：`RosterBatchUpdateState(rawText, parsed, outcome, identityPrompt, isApplying, failure, result)`；没有截图/批次字段。
- `feature/roster/RosterBatchUpdateDialog.kt`：全屏 Dialog，只有文本输入 + 复制提示词 + 解析/预览/应用；注释明确「v3.4 起 App 内不再做截图识别」。
- `feature/roster/RosterViewModel.kt`：构造依赖 `RosterRepository/MemberRepository/RosterCommandRepository/BackupRepository`；批量更新入口 `openBatchUpdate/onBatchTextChange/previewBatch/applyBatch` 全部委托 `batchUpdater`。

### 1.3 现有导入页模式（可复用）

- `feature/imports/ImportRecognitionController.kt`：`ScreenshotGallery.absolutePath → BitmapFactory.decodeFile → WarFrame → OcrEngine.recognizeWar → buildWarCsv`；状态 `RecognitionUi.Running/Failure`，成功只回传 CSV 文本。
- `feature/imports/ImportBatchController.kt`：选中批次 + `war_events.source_batch_id` 的「已导入第 N 场」映射；花名册没有这个 1:1 约束。
- `ScreenshotGallery` / `ScreenshotGrouping`：按 `shot_<批次>_<帧号>.png` 分组；花名册截图与战报同目录、同批次协议。
- `ImportPromptBuilder.rosterPrompt(rosterNames)`：已有花名册提示词（外部 AI 路径可继续用）；Qwen 云端识别走 `table_parsing`，不需要这段提示词。

## 2. 已确认的云端实测结论

- qwen3.5-ocr A 路线（9 张整段面板裁剪，9 次请求）：名字 strict 39/49（79.6%）、归一化 43/49（87.8%）；9/9 HTTP 200；tokens 6048 input + 3058 output，成本约 **0.0091 元/9 张**（远低于 5 分）。
- DeepSeek OCR：输出把名次/等级粘在名字前，解析不稳定且准确率更低；**花名册不接 DeepSeek**。
- `ocr-kit/roster` 模块已有 A/B/C 三条离线流水线与 `RosterOcrGateway` 接缝；A 路线 `RosterPipelineRunner.prepare(frames, FULL_PANEL)` 正好产出 9 张面板图，`RosterText.parseFullPanel` 已能解析 Qwen HTML 表格。

## 3. 接入设计（Qwen only）

### 3.1 OcrEngine 新增 `recognizeRoster`

```kotlin
suspend fun recognizeRoster(
    frames: List<cococr.roster.RosterFrame>,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
): OcrOutcome
```

- 只读 `OcrEngineKind.DASHSCOPE`；没有 Key → `MissingKeys`（**不回退 DeepSeek**）。
- `QwenProvider(apiKey = key, transport = AndroidTransport())`；`RosterPipelineRunner.prepare(frames, RosterPipeline.FULL_PANEL)`。
- 适配 `RosterOcrGateway`：`provider.recognize(png, request.id)` → `RosterOcrResponse(text)`；PNG 编码用 `AndroidImage.pngBytes`。
- `RosterPipelineRunner.runPrepared(...)` → `RosterScanResult.rows` → `名字,职位` CSV（空职位写「成员」）。

### 3.2 新增 `RosterRecognitionController`

镜像 `ImportRecognitionController`：

- `start(fileNames: List<String>)`：解码截图 → `RosterFrame` → `engine.recognizeRoster`；
- 状态沿用 `RecognitionUi`（可复用或抽到共享包）；失败类型 `MissingKeys/ReadFrame/NoFrames/Network`；
- 成功回调 `onFinished(csvText)` → `RosterBatchUpdater.onRecognizedText(csvText)` 填 `rawText` 并清空旧预览。

### 3.3 UI：批量更新弹层加分段

- `RosterBatchUpdateState` 增加：`mode: RosterBatchMode(SCREENSHOT/TEXT)`、`materials: List<ScreenshotBatchUi>`、`selectedBatchId: String?`、`recognition: RecognitionUi?`。
- `RosterBatchUpdateDialog` 顶部加 SegmentedButton「截图 / 粘贴」；截图模式显示材料卡（缩略图 + 张数 + 批次时间 + 更换）和「在线识别（Qwen）」按钮；识别完成自动切到「粘贴」并填入文本。
- 弹层已 216 行，新增的截图面板拆到 `RosterBatchScreenshotPane.kt`，避免超 400 行。
- 材料卡/批次选择器与导入页的 `ImportMaterialCard` / `ScreenshotBatchPickerDialog` 结构相同；第一期可以复制最小实现，后续再抽共享组件。

### 3.4 批次来源

- 花名册没有 `war_events.source_batch_id` 的 1:1 绑定；`RosterBatchController` 直接 `ScreenshotGallery.list()` 按批次分组，按时间倒序提供选择。
- **注意**：截图类型分类/索引（Room `screenshot_batches`）还没实现；本期先显示全部截图批次，不按「战报/花名册」过滤。后续补分类后再过滤到 `ROSTER + UNKNOWN`。

## 4. 改动文件清单

| 文件 | 改动 |
| ---- | ---- |
| `app/.../core/platform/ocr/OcrEngine.kt` | 新增 `recognizeRoster`，只读 DashScope Key |
| `app/.../feature/roster/RosterRecognitionController.kt` | 新增（镜像 ImportRecognitionController） |
| `app/.../feature/roster/RosterBatchController.kt` | 新增（图库批次列表/选择） |
| `app/.../feature/roster/RosterBatchUpdater.kt` | 新增 `onRecognizedText`、模式/批次状态 |
| `app/.../feature/roster/RosterUiState.kt` | `RosterBatchUpdateState` 增字段 |
| `app/.../feature/roster/RosterBatchUpdateDialog.kt` | 加分段控件 + 截图面板 |
| `app/.../feature/roster/RosterBatchScreenshotPane.kt` | 新增（材料卡 + 识别按钮） |
| `app/.../feature/roster/RosterViewModel.kt` | 注入 `OcrEngine/ScreenshotGallery`，接线 controller |
| `app/src/main/res/values/strings_roster.xml` | 新增截图模式/识别文案 |

## 5. 测试与验收

- 单测：`RosterRecognitionControllerTest`（成功/缺 Key/解码失败/网络失败），用 fake `OcrEngine`；
- UI：截图/粘贴切换、识别中进度、识别完成回填；
- 真机：选 9 张花名册截图 → 识别 → 文本填入 → 预览 → 应用；
- 成本：9 张约 0.0091 元，低于 5 分预算；
- 回归：战报导入/识别不受影响；DeepSeek 仍只在战报路径。

## 6. 待确认

1. 花名册截图批次选择先「显示全部批次」还是等截图分类/索引实现后再做？（建议先全部批次，能最快跑通）
2. 「在线识别」按钮的文案与位置：放在「分享给外部 AI」旁边还是下方作为次按钮？（UI-DESIGN-SPEC 7.7.3 要求分享为主、识别为次）