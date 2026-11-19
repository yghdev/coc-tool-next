# ocr-kit — 部落战争截图 OCR 组件（coc-tool-next）

独立 Gradle 工程，**不进 app 的 settings.gradle.kts**，可单独构建与测试。
端到端流水线：截图 → 几何裁剪 → CNN 数星 → 云 OCR → 表格/文本解析 → 校验 →
跨帧按 rank 字段级合并 → 名单匹配 → App CSV 行。

## 模块

| 模块 | 内容 |
|---|---|
| `core` | 纯 Kotlin 无平台依赖：几何（Geometry/Resize/Cnn/Stars）、解析（Table/Parse）、合并（Pipeline）、名单（NameMatch）、Provider（Qwen/DeepSeek）、门面（CocOcr）。仅依赖 kotlinx-serialization-json 1.8.1 |
| `jvm` | JVM 适配 + CLI：JvmImage（BufferedImage↔RgbImage、PNG 编码）、JvmTransport、MainKt |
| `android` | Android 适配：AndroidImage（Bitmap 缓存像素数组 + PNG compress）、AndroidTransport |

## 构建与测试

```powershell
# 仓库根 wrapper 复用（JAVA_HOME/ANDROID_HOME 由 scripts/gradlew.ps1 或环境变量提供）
E:\projects\coc-tool-next\gradlew.bat -p E:\projects\coc-tool-next\ocr-kit :core:build :jvm:build :android:assembleDebug
```

对齐测试（9 组，全部对照 Python 原实现逐帧逐字段比对，向量在 `jvm/src/test/resources/vectors/`）：
gray / resize / cnn / geometry / parse / table / namematch / pipeline-replay / stars。
`OCR_TEST_ROOT` 环境变量指向 `E:/projects/OCR`（默认值）。

## CLI（验收用）

```
jvm.bat full --roster roster.txt --out <存OCR文本目录> --csv out.csv <png...>
jvm.bat ocr [--out dir] <png...>   # 单引擎识别原文
```
引擎自动选择：有 `DASHSCOPE_API_KEY` → qwen3.5-ocr（table_parsing，主选）；
否则 `DEEPSEEK_API_KEY` → DeepSeek tools/ocr（备选，multipart text_recognition）。

## App 接入（后续）

1. 依赖方式：把 `core` 源码目录（或打成 aar）加入 App；唯一外部依赖
   kotlinx-serialization-json 已在 App 版本目录中。**不新增第三方依赖，符合 AGENTS 红线**。
2. 调用入口（core 门面，无平台 API）：

```kotlin
val cnn = StarCnn.fromResource()                      // core 资源 star_cnn.json
val frames = bitmaps.map { WarFrame(name, AndroidImage(bmp)) }
val res = CocOcr.fullScan(
    cnn, QwenProvider(dashscopeKey, transport = AndroidTransport()),
    frames, rosterNames, PngEncoder { AndroidImage.pngBytes(it) },
) { frameName, ocrText -> cache.save(frameName, ocrText) }
// res.rows: List<List<String>>，列：成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号
// res.merged: List<OcrRow>  结构化行（rank/name/stars/a1p/a1t/a1u/a2p/a2t/a2u/issues/sources）
// res.frameDebug: List<String> 每帧诊断
```

3. 网络在调用线程执行（不做内部线程切换），App 侧自行包协程/worker；
   Provider connectTimeout 15s / readTimeout 180s。
4. CSV 字段约定：未使用的进攻 → 对手序号写 `0`；缺失摧毁率写 `-1`。

## 结果质量（9 张 real 帧真值验收）

| 字段 | 命中 |
|---|---|
| name_raw | 40/40 |
| stars | 40/40（starsText 文本星数优先于 CNN 误检） |
| pct | 40/40 |
| tgt | 39/40（rank31 a2 对手序号 33≠23：OCR 单字符误读，名单匹配不覆盖对手号，框架层不可修） |

## 可疑行兜底（fallback）与双引擎

- `CocOcr.fullScan` 增加 `fallbackProvider: OcrProvider? = null` 与 `onFallbackText: (frame, text) -> Unit`。
- 帧内出现 MISSING_ 或 NAME_ 开头的可疑行时，用兜底引擎对同一裁剪图整帧重识别，
  按 `Pipeline.applyFallback`（与 Python verify_full 逐字一致：MISSING 整组且兜底 a1/a2 全有 → 整组替换，否则逐格补）修复。
- CLI 双引擎：DASHSCOPE_API_KEY 优先主 qwen3.5-ocr、DeepSeek 兜底；只有 DEEPSEEK_API_KEY 则主 DeepSeek。单一 key 无兜底。
- CLI 产物：`<stem>.txt`（主引擎文本）、`<stem>.fb.txt`（兜底引擎文本，触发才有）。
- **解析器放宽**（Table.kt，与 Python ocr_table.py 同步）：
  1. PCT_RE 允许百分比后跟 `★☆`（「76% ★★★」同格）；
  2. TARGET_HEAD_RE 去掉 `(?!\d)` 守卫（「35.35.6547」对手名粘连 → tgt=35）。
- **验收（live，qwen 主 + DeepSeek 兜底，unused↔0 归一）**：war-1（40 行）stars/pct/tgt 40/40、name 39/40（名册变体字）；war-2（35 行）stars/pct/tgt 35/35、name 34/35（同一名册变体字）。
- **Gradle 坑**：`:jvm:build` 含 test，test 失败则 installDist 不执行 → live 用旧二进制；先 test 全绿再 `:jvm:installDist -x test` 或单独调用。

## 设计要点（防止后人踩坑）

- **Python round 是银行家舍入**：Kotlin 统一 `Math.rint`（Geometry.pround）。
- **row_bands 卷积是 float32 kernel**（1f/11f 顺序点积），浮点精度对齐到 ±0.007 内，
  阈值边界行不可再动。
- **CNN 输入是 [0,1] 归一化灰度**，不是 0-255 原始值；窗口尺寸 = (s/2)*2（奇数 s 截 1）。
- **mergeRank 星数优先级**：OCR 文本提取的 starsText（★/☆ 列）众数 > CNN 星数众数 > -1。
- **ocr-kit 是独立工程**：不进 app settings，不共享 app 的依赖版本目录；
  AGP 8.9.2 / Kotlin 2.1.21 与 App 一致，Gradle wrapper 8.11.1（仓库根）。
- **禁止在 core 用 `(?U)` 正则标志**（UNICODE_CHARACTER_CLASS）：Android ICU 不支持，会抛 PatternSyntaxException（JVM 测试全绿也不暴露）。空白/词字符处理统一走 `UnicodeChars.kt`（collapseSpaces/stripNonWord/stripLeadingTrophy/stripGluedTrophy），语义与 Python re 对 str 默认的 Unicode 行为逐字符对齐。
- 所有源文件 ≤400 行（AGENTS 红线）。
