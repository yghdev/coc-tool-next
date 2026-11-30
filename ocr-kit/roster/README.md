# roster — 花名册截图 OCR 离线模块

独立于 App 的纯 Kotlin 模块，用来开发和调试花名册截图识别；**联网 OCR 还没接**，
通过 [RosterOcrGateway](src/main/kotlin/cococr/roster/RosterGateway.kt) 留了接缝。

## 三条流水线

| 流水线 | 做法 | 请求数 |
| --- | --- | --- |
| A `FULL_PANEL` | 整段面板（名次 + 名字 + 职位）一次 OCR | 每帧 1 次 |
| B `NAME_CELL` | 每行裁「名次条 + 名字条」一个格子，逐格 OCR | 每行 1 次 |
| C `NAME_SHEET` | 所有格子拼成 M×N 网格，一次 OCR | 整批 1 次 |

## CLI

```text
jvm.bat roster --pipeline a|b|c --out <dir> [--truth <csv>] [--text-dir <dir>] \
               [--montage <png>] [--scale 2] [--columns 6] <图片...>
```

- 不传 `--text-dir`：只做裁剪/拼接，输出 `<out>/requests/*.png` 与 `montage.png`，不发网络请求。
- 传 `--text-dir`：读取 `<请求 id>.txt` 作为 OCR 文本，跑通解析/合并/真值对比，输出
  `out.csv` 与 `report.md`。请求 id 形如 `Screenshot_xxx#0`（B 路线）或 `sheet`（C 路线）。
- `--truth` 指向 `Material/Roster/Roster.csv` 可得到名字/职位准确率。

## 后续接入联网 OCR

实现 `RosterOcrGateway`（入参 `RosterOcrRequest` + PNG 字节，返回 `RosterOcrResponse`），
在 CLI 里把 `DirectoryRosterOcrGateway` 换成新实现即可；裁剪、拼接、解析、合并、报告都不动。
`CachingRosterOcrGateway` 已提供按 PNG SHA-256 的文件缓存，重复调试不会重复计费。
