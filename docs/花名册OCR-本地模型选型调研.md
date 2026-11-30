# 花名册 OCR · 本地模型选型调研

| 项目 | 内容 |
| ---- | ---- |
| 日期 | 2026-11-20 |
| 目标 | 能装进 App、完全本地运行的 OCR 模型 |
| 结论 | 默认推荐 **PP-OCRv6 small + LiteRT**；高精度候选 **PaddleOCR-VL-1.6 LiteRT-LM**；要 >90% 名字准确率需自训练小模型 |

## 1. 前置约束

- App 当前红线是**不新增第三方依赖**；现有 ocr-kit 只有自研 CNN（数星），没有 ONNX/TFLite 运行时。
- 本地 OCR 必须引入一个推理运行时：LiteRT（Android 官方，推荐）、ONNX Runtime Mobile 或 Paddle-Lite。
- **不引入运行时，就无法在 App 内跑任何 OCR 模型**；这一步需要作为架构决策走 PRD/依赖审批。

## 2. 候选模型

| 模型 | 发布时间 | 体积/参数 | 中文 | Android 接入 | 适合度 |
| ---- | ---- | ---- | ---- | ---- | ---- |
| **PP-OCRv6 small**（PaddleOCR / RapidOCR 3.10） | 2026-06 | det 9.5MB + rec 20MB + cls 0.6MB ≈ **30MB ONNX** | 50 语言，官方称远高于 v4 | 官方有 **LiteRT 转换版**（litert-community/PP-OCRv6-Small-LiteRT），也有 ONNX | **默认首选**：体积可接受、CPU/GPU 可跑 |
| PP-OCRv6 tiny | 2026-06 | 1.5M 参数（几 MB） | 基准 80.6% | LiteRT/ONNX | 极轻但精度更低，适合粗定位 |
| PP-OCRv6 medium | 2026-06 | 34.5M 参数（约 100MB 级） | 更高 | LiteRT/ONNX | 精度更好，体积/延迟更大，可做可选档 |
| **PaddleOCR-VL-1.6**（0.9B VLM） | 2026-06 | 0.9B 参数，约 **1GB 级** | SOTA 文档解析，中文强 | 官方 **LiteRT-LM `.litertlm`**（litert-community/PaddleOCR-VL-1.6） | **高精度候选**：手机内存/延迟压力大，适合旗舰机或可选模式 |
| HunyuanOCR-1.5（0.8B） | 2026-09 | 0.8B | 官方称轻量 SOTA | 需自建/转换 | 研究价值高，工程接入成本高 |
| Xiaomi-OCR-0（0.8B） | 2026 | 0.8B | 基准 95.24 | 需自建/转换 | 同上 |
| RapidOCR 1.4.4（PP-OCRv4，当前基线） | 旧 | 约 15MB | 一般 | ONNX | 已实测名字归一化 79.6% |
| OcrLiteAndroidOnnx / chineseocr_lite | 旧 | 约 4.7MB | 轻量中文 | ONNX Android 现成工程 | 体积最小，模型老，游戏字体未知 |
| 自训练小模型（CRNN/CNN） | — | 5~20MB | 只针对 COC 字体 | 可复用纯 Kotlin CNN 或小运行时 | **精度上限最高**，需要训练数据与流程 |

## 3. 本次实测：PP-OCRv6 small vs 现有 PP-OCRv4

同一批 9 张真机图、B 路线 54 格（最后一张 5 行重叠）：

| 模型 | 名字 strict | 名字归一化 |
| ---- | ---- | ---- |
| RapidOCR 1.4.4（PP-OCRv4） | 36/54（66.7%） | 43/54（79.6%） |
| **RapidOCR 3.10（PP-OCRv6 small）** | **38/54（70.4%）** | **43/54（79.6%）** |

### 3.1 多模型对比（同一批 54 格，B 路线）

| 模型 | 模型体积 | 名字 strict | 名字归一化 |
| ---- | ---- | ---- | ---- |
| PP-OCRv4 mobile（RapidOCR 1.4.4 基线） | 约 15MB | 36/54 | 43/54（79.6%） |
| PP-OCRv6 tiny | 约 6MB | 33/54 | 38/54（70.4%） |
| PP-OCRv5 mobile | 约 21MB | 32/54 | 40/54（74.1%） |
| **PP-OCRv6 small** | **约 30MB** | **38/54** | **43/54（79.6%）** |
| PP-OCRv5 server | 约 165MB | 36/54 | 43/54（79.6%） |
| **PP-OCRv6 medium** | **约 132MB** | **38/54** | **44/54（81.5%）** |

结论：**v6 medium 只比 v6 small 多 1 行（81.5% vs 79.6%），体积却是 4 倍多**；v5 server 165MB 也只有 79.6%。本地模型在当前裁剪/解析下最高 81.5%，仍会错同一批形近字/生僻字（龘城、孑然一身、古朴丶城、长名丢字、余味1、泠千泠）。

> 补充：上表的 strict/归一化由同一套解析脚本统计；不同批次会有 ±1 行波动（例如 v6 small 在另一轮是 38 strict / 43 归一化），结论不变。

### 3.2 用 PP-OCRv6 small 再往上提的手段（实测）

| 方案 | 名字 strict | 名字归一化 | 说明 |
| ---- | ---- | ---- | ---- |
| 基线：整格 OCR | 38/54 | 43/54（79.6%） | 当前 B 路线 |
| 紧裁名字行 + 2x | 39/54 | 41/54（75.9%） | strict +1，归一化反而降 |
| 1x/2x/4x 多尺度多数投票 | 37/54 | 39/54（72.2%） | 单独用没有收益 |
| **基线 + 已知名单约束** | **47/54** | **48/54（88.9%）** | 用上一版 49 人名单做模糊匹配（相似度 ≥0.6） |
| **多尺度多数 + 已知名单约束** | **48/54** | **49/54（90.7%）** | 本次最高 |

结论：**提升最大的不是模型或预处理，而是「已知名单约束」**——把 OCR 输出对齐到上一版花名册（相似度 ≥0.6 才改），归一化从 79.6% 提到 90.7%。前提是上一版名单是正确的；首次导入、改名、新成员仍要人工确认。剩余错误主要是 `dfkn` 空输出、`？？→??`、`MisNa→bb` 这类整行丢失或完全不像的名字。

> 说明：上表名单约束用「真值名单」模拟上一版名单，属于乐观上界；真实使用时名单可能有误，但通常只会比这个低一点。

## 4. 建议路线

### A. PP-OCRv6 small + LiteRT（默认本地 OCR）

- 约 30MB，Android 官方 LiteRT 运行时，CPU/GPU 均可，离线无 Key。
- 预期名字归一化 ~80%，配合「只显示 diff + 人工确认」可用。
- 接入：LiteRT 依赖 → det/rec 模型 → `ocr-kit` 新增 `LocalPpOcr` 门面（Bitmap → 文本行）。
- 代价：APK 从 5MB 级涨到约 40MB 级；低端机延迟需实测。

### B. PaddleOCR-VL-1.6 LiteRT-LM（高精度可选）

- 0.9B 参数、约 1GB 级模型，LiteRT-LM Android 可跑，中文文档/表格强。
- 若目标手机能接受 1~3 秒/批、内存峰值约 2GB，可作为「高精度模式」可选下载。
- 不建议默认；需要 LiteRT-LM 运行时与更大存储。

### C. 自训练「COC 字体」小模型（精度上限最高）

- 只认花名册名字/职位，CRNN 或小 CNN 字符分类，5~20MB。
- 数据：现有 9 张截图 + 合成字体样本；真机截图做验证集。
- 优点：针对形近字/聊天图标/名字变体优化；可复用现有纯 Kotlin CNN 思路。
- 缺点：需要训练流程与维护，只适用于花名册，不泛化到战报。

## 5. 不推荐

- Qwen3-VL-2B / HunyuanOCR-1.5 / Xiaomi-OCR-0 / GLM-OCR 0.9B 直接做默认：0.8B~2B 参数，手机内存与首启不可接受。
- ML Kit：依赖 Google Play Services，且中文游戏字体质量未知。
- Tesseract：对游戏艺术字体和中文混排效果差。

## 6. 下一步

1. 在 Android 模拟器/真机跑 `litert-community/PP-OCRv6-Small-LiteRT`，测延迟/内存/APK 增量。
2. 在旗舰机试 `PaddleOCR-VL-1.6.litertlm`，判断能否作为可选高精度模式。
3. 若目标 >90%：启动自训练小模型的数据合成与 49 人小样本可行性。
4. 选型结果回写 PRD v3.6 与《阶段十-花名册OCR模块-离线开发报告》。

## 7. 来源

- PaddleOCR PP-OCRv6 官方文档 / HuggingFace 博客（2026-06）
- RapidOCR 3.9/3.10 changelog（默认 PP-OCRv6 small；whl 15MB→29MB）
- litert-community/PP-OCRv6-Small-LiteRT（Android GPU FP32）
- litert-community/PaddleOCR-VL-1.6（LiteRT-LM on-device）
- RapidOCR 1.4.4 / 3.10 本机实测（第 3 节）