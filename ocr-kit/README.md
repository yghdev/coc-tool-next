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
| `roster` | 花名册截图 OCR 的离线模块（裁剪/拼接/解析/合并/报告）；联网 OCR 通过 `RosterOcrGateway` 留缝 |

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
jvm.bat rows --out <dir> --csv out.csv <png...>   # 按行切块 + JSON（真实 qwen）
jvm.bat strips --out <dir> <png...>               # 只做裁剪样张，不联网
jvm.bat ocr [--out dir] <png...>   # 单引擎识别原文
jvm.bat roster --pipeline a|b|c --out <dir> [--truth <csv>] [--text-dir <dir>] <图片...>  # 花名册离线调试
```

## 统一行裁剪（战报 / 花名册共用 `RowGrid`）

战报与花名册现在用同一套几何：调用方只提供「行锚点」游程（战报=右侧金色总星徽章，花名册=左侧彩色名次徽章），
`RowGrid.fromRuns` 负责：

- 只用高度接近中位数的干净游程算行距，两行合并的游程既不参与行距、也不能支撑网格位；
- 以首个干净游程中心铺等距网格，只在「首个到末个被支撑位」之间成行——中间漏检的锚点按行距补齐
  （整行高亮会让名次徽章消失，缺一格不等于缺一行）；干净锚点少于 3 个视为不是成员列表，不铺网格；
- 条带高度固定 `RowStrips.HEIGHT = 130`，必须完整落在浅色面板内（面板外的深色背景就是表格上下边界），
  且槽位上的锚点要完整落在条带内并留 4px 边距，否则计入 `skippedIncomplete` **严格剔除**；
- 条带上下边若压在屏幕黑底上（滚动截屏只露出半行、其余被导航栏黑边取代）同样剔除；
- 花名册上传图从「名次条+名字条拼接格」改为与战报一致的整行条带（面板整宽 × 130）。

## 跨帧重叠行去重（战报 / 花名册共用 `RowOverlapDedupe`）

滚动截屏的相邻帧会重叠若干行（上一帧末尾 = 下一帧开头）。`RowOverlapDedupe.duplicates` 只比这一种形态：

- 行签名 `RowFingerprint.bandSignature`：保留 y 全分辨率、x 取 2%–55% 降采样到 64 列（滚动错位是纵向的）；
- 对重叠量 1..5 逐一比对，只在「平均差 ≤ 5 且重叠里最差的一行 ≤ 5」的重叠量里取平均最小的那个；
- 比较时丢掉条带上下各 24 行：那里是行卡片边框/屏幕黑边，同一行在两帧里也能差十几；
- 判为重复时**删上一帧那份、保留下一帧那份**（后一帧里该行离上下边界更远，裁切更完整）；
- 判不准就一行都不删——宁可留重复，也不删真人。

战报与花名册都先跑这一层，再交给各自的排名去重。

## 上传行回归锁（`UploadRowsTest`）

App 最终上传哪些行，由 `ocr-kit/jvm/src/test/kotlin/cococr/jvm/UploadRowsTest.kt` 锁住，
素材是 `jvm/src/test/fixtures/{war,roster}` 里的真实截图（JPEG，随代码走）：

| 场景 | 断言 |
|---|---|
| 战报 9 帧 | 裁剪出的行去掉跨帧重叠后，**只上传 35 条**，且没有同一条被上传两次 |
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