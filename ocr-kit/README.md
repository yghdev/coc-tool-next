# ocr-kit — 部落战争截图 OCR 组件（coc-tool-next）

独立 Gradle 工程，**不进 app 的 settings.gradle.kts**，可单独构建与测试。
端到端流水线：截图 → 几何裁剪（切成行条带）→ 云 OCR（逐行读出全部字段，含总星数）→ 表格/文本解析 → 校验 →
跨帧按 rank 字段级合并 → 名单匹配 → App CSV 行。

## 模块

| 模块 | 内容 |
|---|---|
| `core` | 纯 Kotlin 无平台依赖：几何（Geometry/RowLines/RowStrips）、解析（Table/Parse/RowJson）、合并（Pipeline/RowCluster）、名单（NameMatch）、Provider（Qwen）、门面（CocOcr）。仅依赖 kotlinx-serialization-json 1.8.1 |
| `jvm` | JVM 适配 + CLI：JvmImage（BufferedImage↔RgbImage、PNG 编码）、JvmTransport、MainKt |
| `android` | Android 适配：AndroidImage（Bitmap 缓存像素数组 + PNG compress）、AndroidTransport |
| `roster` | 花名册截图 OCR 的离线模块（裁剪/拼接/解析/合并/报告）；联网 OCR 通过 `RosterOcrGateway` 留缝 |

## 构建与测试

```powershell
# 仓库根 wrapper 复用（JAVA_HOME/ANDROID_HOME 由 scripts/gradlew.ps1 或环境变量提供）
E:\projects\coc-tool-next\gradlew.bat -p E:\projects\coc-tool-next\ocr-kit :core:build :jvm:build :android:assembleDebug
```

对齐测试（对照 Python 原实现逐帧逐字段比对，向量在 `jvm/src/test/resources/vectors/`）：
gray / geometry / parse / table / namematch / pipeline-replay。
CNN 数星与 resize 已移除（星数改由模型读数），对应向量与用例同批删除。
`OCR_TEST_ROOT` 环境变量指向 `E:/projects/OCR`（默认值）。

## CLI（验收用）

```
jvm.bat full --roster roster.txt --out <存OCR文本目录> --csv out.csv <png...>
jvm.bat rows --out <dir> --csv out.csv <png...>   # 按行切块 + JSON（真实 qwen）
jvm.bat strips --out <dir> <png...>               # 只做裁剪样张，不联网
jvm.bat ocr [--out dir] <png...>   # 单引擎识别原文
jvm.bat roster --pipeline a|b|c --out <dir> [--truth <csv>] [--text-dir <dir>] <图片...>  # 花名册离线调试
jvm.bat roster --pipeline b --live --out <dir> <png...>   # 花名册直连 qwen（含名次 montage 去重）
```

`rows` 与 `roster --live` 结束时会打印一行计费用量：

```
TOKENS requests=38 input=21032 output=5334
```

`usage` 由 [QwenProvider] 从响应体解析进 `OcrText.inputTokens / outputTokens`，再经 `MeteredProvider`
累加。价格见 [阿里云百炼价目](https://help.aliyun.com/zh/model-studio/model-pricing)（qwen3.5-ocr：
输入 0.5 元 / 百万 token、输出 2 元 / 百万 token）；主仓库 [README](../README.md#识别费用参考)
有 50 人满员的实测折算。`roster --live` 会把 App 里的「先读名次 montage 去重、再逐行识别」
一起跑一遍，所以它的请求数就是真机上的请求数。

## 统一行裁剪（战报 / 花名册共用 `RowLines`）

战报与花名册现在用同一套几何，**首选行分隔线**（`RowLines`，v3.10 起）：

- **线判据**：面板内每行灰度横向标准差 < 20 且比上下邻域（滑动均值窗口 = 51 × 面板高 / 1009）暗 > 8 视为一条缝；
  连续行合成峰、距离过近的线只留更强的一条。所有阈值按面板高度归一化，**不含绝对像素常量**；
- **批次共识行距**：各帧自算行距（相邻线间距中位数）的中位数；分隔线少于 4 条的帧不参与，其切行一律用共识值
  （列表顶部那帧会被部落信息面板、按钮条与「成员 50/50」分隔带干扰，自算行距偏小，实测 71 vs 真实 87）；
- **行候选**：相邻两条线的区间，高度落在 **0.80–1.10 倍行距**；条带高度即该区间高度，**不再固定 130px**
  （130 只是 2388×1080 这一档的行距）；
- **成员行硬门控**：右侧金色总星底板占比 **≥ 5%**（实测成员行恒 ≥ 11%，非成员行为 0）；花名册把门控换成
  「左侧名次列高饱和彩色像素占比 ≥ 12%」；
- **边缘行按整行处理**：贴着列表上/下边缘的那一行，若面板边缘到最近一条分隔线的距离落在 0.80–1.10 倍行距，
  说明它仍是一整行，照常切出上传；距离更近说明只露了一半，**不上传**，交给相邻帧的重叠区覆盖；
- 条带上下边若压在屏幕黑底上（滚动截屏只露出半行、其余被导航栏黑边取代）同样剔除；
- **线条失效时兜底**：合成图、旧主题、非常规页面等切不出线的帧，退回徽章游程铺网格（`RowGrid.fromRuns`，
  条带高度用 `RowStrips.HEIGHT = 130`）；干净锚点少于 3 个视为不是成员列表，不铺网格。

## 并发识别（`OcrBatch`）

行条带彼此独立，串行发请求就是在等网络：45 条完整行 × 每次约 1.2 秒 ≈ 一分钟。
`CocOcr.fullScanRows` 的 `concurrency` 参数把条带交给 `OcrBatch.recognizeAll`：

- 固定大小线程池（上限 `OcrBatch.MAX_CONCURRENCY = 12`），**结果按提交顺序收集**，
  合并、聚类、溯源长图的输入顺序与串行版本完全一致；
- 只对 429 / 5xx 重试（最多 3 次，线性退避），其它错误立即整批中止；
- `concurrency = 1` 即旧行为（测试默认），App 侧传 `MAX_CONCURRENCY`。

实测（MuMu 模拟器，战报 9 帧 → 38 条条带，DashScope qwen3.5-ocr）：

| 并发 | 识别总耗时（`ocr=`） |
|---|---|
| 串行（旧） | ≈ 60 s |
| 8 路 | 9.6 – 10.4 s |
| 12 路 | **7.6 – 9.0 s** |
| 16 路 | 9.2 s（累计请求耗时反而从 56 s 涨到 68 s，撞限流排队） |

12 路是拐点：再往上只是把排队时间换成更长的单请求。溯源长图（`trace=`）81–139 ms，可忽略。

## 跨帧重叠行去重（战报 / 花名册共用 `RowOverlapDedupe`）

滚动截屏的相邻帧会重叠若干行（上一帧末尾 = 下一帧开头）。`RowOverlapDedupe.duplicates` 只比这一种形态：

- 行签名 `RowFingerprint.bandSignature`：保留 y 全分辨率、x 取 2%–55% 降采样到 64 列（滚动错位是纵向的）；
- 对重叠量 1..5 逐一比对，只在「平均差 ≤ 5 且重叠里最差的一行 ≤ 5」的重叠量里取平均最小的那个；
- 比较时丢掉条带上下各 24 行：那里是行卡片边框/屏幕黑边，同一行在两帧里也能差十几；
- 判为重复时**删上一帧那份、保留下一帧那份**（后一帧里该行离上下边界更远，裁切更完整）；
- 判不准就一行都不删——宁可留重复，也不删真人。

战报与花名册都先跑这一层，再交给各自的去重：战报按「名字 + 名次」结构化聚类（`RowCluster`），
花名册按名次 + 行指纹（`RosterRankDedupe`）。判不准就一行都不删。

## 上传行回归锁（`UploadRowsTest`）

App 最终上传哪些行，由 `ocr-kit/jvm/src/test/kotlin/cococr/jvm/UploadRowsTest.kt` 锁住，
素材是 `jvm/src/test/fixtures/{war,roster}` 里的真实截图（JPEG，随代码走）：

| 场景 | 断言 |
|---|---|
| 战报 9 帧 | 45 条完整行里，相邻帧重叠的 7 条不上传，**只上传 38 条**，且没有同一条被上传两次 |
| 花名册 11 帧 | 第 28 名在 07、08 两帧各出现一次，去重后**只上传 50 条**，请求 id 不重复 |

这两条断言就是「行上传模型」的验收口径：条带必须是一整行、每行只上传一次。

## 花名册去重（名次优先，指纹兜底）

`RosterRankDedupe.select` 的分层顺序：

1. 名次 montage OCR 成功 → 直接用名次；
2. 同帧名次连续 → 枚举起始名次，取与 OCR 数字吻合最多的起点，补出该帧缺失名次；
3. 同名次跨帧只保留一行；
4. 名次仍未知的行用行图像 dHash 跨帧兜底；判不出来就保留，绝不为去重吞行。

名次 OCR 不足一半时整批跳过去重。

## 花名册合并（名字主键）

`RosterMerge` 不再按 rank 分组（在线绿点会盖住名次）：

- 非空名字按归一化名字分组；可传 `knownNames` 先用编辑距离把 OCR 变体归一到已知花名册身份；
- 同名组内用行图像 dHash（横向 20%–80% 名字区，Hamming ≤ 6）区分同名不同人；
- 每簇选字段更完整的一行，role/rank 缺失从同簇补；按首次出现顺序（帧序 + 帧内行号）排序，rank 缺失不再被塞到末尾。