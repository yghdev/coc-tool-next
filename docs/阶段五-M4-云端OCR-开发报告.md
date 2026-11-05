# 阶段五（M4）开发报告：可选云端 OCR 截图通道

| 项 | 内容 |
|---|---|
| 阶段 | **M4 云端 OCR**（用户明确选择云方案；本地 OCR 选型失败已记录在 `docs/M4-OCR-选型验证.md`） |
| 版本 | 0.6.1（versionCode 9） |
| 验证 | `assembleDebug` ✅；全量 **1127 tests / 0 失败 / 0 跳过**（M4 新增 211）；真机 DeepSeek 7 图端到端识别→预览→保存 |
| 范围 | 可选云通道；默认 CSV/本地链路不变；**不静默上传、不后台联网** |

---

## 1. 产品边界变更（已获用户确认）

原 PRD 1.1 / 8.5 为「纯本地、零网络」。用户试用后明确选择云端方案，当前变更为：

- **默认仍完全离线**：CSV、列表、详情、统计、备份等全部本地运行；
- 云端 OCR 是**可选入口**：必须由用户主动配置供应商/Key，并在每次上传前确认；
- 仅用户点击「从截图识别（云端）」时发起 HTTPS 请求；无后台任务、无自动上传、无遥测；
- App 增加 `INTERNET` 权限；Manifest `usesCleartextTraffic=false`；
- 截图会离开设备（供应商可见），必须在隐私弹层明确展示 provider/model/张数/名单注入情况；
- API Key 由用户自己的账号承担费用；App 不内置任何 Key。

---

## 2. 完成能力

### 2.1 供应商与模型配置（设置 → 云端 OCR）

- 多套 **provider profile**：名称、协议、Base URL、模型、Temperature、图片长边/JPEG 质量、保存/删除/设为当前；
- 协议适配：
  - **OpenAI 兼容 Chat Completions**（DeepSeek、Qwen、多数中转）；
  - **OpenAI Responses API**；
  - **Anthropic Messages API**（x-api-key + anthropic-version；第一版不支持 thinking）；
- **模型能力自动发现**：GET `/models`（三协议各自的认证/路径），解析 `input_modalities` / `effort.supported_levels` / `default_level` / token 上限；
- **静态兜底**：接口不返回能力时使用内置表（DeepSeek 额外包含实测可用的 `none`；Claude/Qwen/GPT 图片能力）；
- **手动覆盖**：模型名、思考强度均可手输；
- **测试连接**：1x1 图片真实 probe，显示耗时/模型/样例文本；
- **API Key 安全**：Android Keystore AES/GCM 加密后存 SharedPreferences；UI 只写/查/清，**不可读回明文**；错误信息不含 Key。

### 2.2 思考强度

- 仅 DeepSeek 显示/发送：`none / low / high / max`（实测 `none` 7 图约 7–8 秒、6–7k tokens，星数 100%）；
- 模型声明的 `effortLevels` 优先；无声明时显示「默认/none/low/medium/high/max/自定义」并提示“接口未声明，可手动尝试”；
- Anthropic 隐藏并提示暂不支持；
- 不发送不支持的参数；Anthropic 忽略 effort。

### 2.3 提示词

- 战报 / 花名册两套模板，**用户可见、可编辑**；
- 占位符 `{{roster}}`、`{{image_count}}`；
- 默认追加固定 JSON 输出契约（可在设置关闭），避免用户误改格式导致解析失败；
- 「恢复默认」；
- includeRoster 开关（关闭后提示词不注入名单，保护隐私/降低 token）；
- 规则：提示词不注入任何 API Key/截图内容，仅注入用户选择的名单。

### 2.4 导入截图通道

- 相册 `PickMultipleVisualMedia(9)` 多选；
- 无 active profile / 无 Key：**不调用服务**，引导去设置；
- 隐私确认（provider + model + 张数 + 是否附带名单）；
- **可选自动裁剪**（设置里开关）：
  - 横屏 COC 截图启发式：亮度采样找亮色表格包围盒，去掉左右游戏背景/上方页签/底部按钮；
  - 安全边距，宁可不裁也不切姓名/星数；
  - 竖屏/检测失败/收益不足 → 回退整图；
- 按 profile 的 `imageMaxSide` / `imageQuality` 压缩 JPEG；
- 调 `CloudOcrService` → 解析 JSON → **复用现有 CSV 通道**（`CsvImportParser`）→ 原预览/身份/保存，UI 无“通道分支”；
- 失败分类：无 Key/网络/认证/HTTP/图片不支持/未识别到成员/JSON 解析失败；
- 进度遮罩、防重复点击、错误 Snackbar/设置引导。

### 2.6 花名册截图云识别 → 批量更新

- 花名册页 → 批量更新 → 「从截图识别（云端）」；
- 相册多选（≤9）→ 无配置/无 Key 不调用服务 → 隐私确认（provider/model/张数/名单注入数）；
- 解码/裁剪（竖屏回退整图）/压缩 → `CloudPromptRenderer(ROSTER)` → `CloudOcrService` → `CloudResponseParser.parseRoster` → `CloudCsvBuilder.rosterCsv`；
- 自动填入现有批量更新文本并触发 `previewBatch()`，进入四类差异预览；应用前仍走 FR-8.3 自动备份；
- 复用现有 `RosterBatchParser` / 差异计划 / 应用链路，不新造保存链路；
- 修复 `RosterBatchParser` 对 RFC4180 引号的支持：名字含半角/全角逗号时不再被拆列。

### 2.5 高内聚低耦合

```text
domain/cloud/       纯契约 + PromptRenderer + CloudResponseParser + CloudCsvBuilder
data/cloud/         HTTP transport / 三协议 adapter / 模型发现 fallback / 加密 Key /
                    ConfigRepository / CloudOcrService
feature/cloudsettings/  设置页（只依赖 service/config，不碰 Key）
feature/imports/cloud/  截图管线（picker/裁剪/压缩/构建 CSV→原导入 VM）
```

- UI **只依赖 `CloudOcrService`**；Key 在 data 层内部解析，不进 ViewModel/Composable/日志；
- 云识别结果不另造草稿，直接转 CSV 复用既有解析/预览/保存；
- 协议差异收敛在 data/cloud adapter；新增协议只需新增 adapter + capability；
- 导入 VM 未膨胀：云逻辑独立 `CloudImportViewModel`，原 `ImportViewModel` 未改。

---

## 3. 测试与真机验收

### 3.1 测试

| 层 | 新增测试 |
|---|---|
| domain/cloud（解析/CSV/提示词/约束） | 61（含全角逗号回归） |
| data/cloud（三协议请求/响应、URL、发现/fallback、probe、Key、配置、service） | 50 |
| feature/cloudsettings（VM/Compose） | 28 |
| feature/imports/cloud（importer/裁剪/VM/Compose） | 38 |
| feature/roster/cloud（花名册云识别/批量更新入口） | 32 |
| 真机发现的 CSV 未转义逗号名字解析回归 | 2 |
| domain roster 引号名字 / cloud roster CSV 回归 | 2 |
| **M4 合计 / 全量** | **211 / 1127**，0 失败 |

关键回归：中文逗号名字 `小样，我就这样` 曾因 `CsvTextCleaner` 把引号外全角逗号当分隔符而拆成 8 列；云 CSV builder 已把全角逗号纳入引号转义，真机复测 35 行正常预览/保存。

### 3.2 真机（vivo V2270A / Android 15）

- 配置 DeepSeek 官方：Base URL `https://api.deepseek.com`、模型 `deepseek-flash`、Key 加密保存、effort `none`；
- 「测试连接」成功：**810 ms · deepseek-flash · 样例 OK**；
- 「获取模型」成功发现 `deepseek-flash`；
- 7 张 war-2 滚动截图 → 自动裁剪/压缩 → 云端识别 → **35 行** → CSV → 预览 → 保存成功（0261102，35 人）；测试后已删除该战报；
- 错误路径：选到非战报图时提示「rows 为空：没有识别到任何成员」，不产生半份数据；
- 截图：`docs/screenshots/m4-cloud-settings.png`、`m4-cloud-models.png`、`m4-cloud-preview.png`。

### 3.3 真实 API 评测（详见 `docs/M4-DeepSeek-官方API-评测.md`）

- DeepSeek `deepseek-flash` + `reasoning_effort=none` + 7 图：约 7–8 秒、6–7k tokens；
- war-1：40/40 行，姓名 95%（花名册纠正后），星数 100%，进攻 100%；
- war-2：35/35 行，姓名 94.3%，星数 100%，进攻 100%；
- 关闭思考比 low/high 更快、更省且更准；high 反而更差更慢。

---

## 4. 已知限制 / 偏差

1. **本地 OCR 未交付**：A 方案（随包 ML Kit 中文）在真实游戏字体上姓名/星数不可用，已记录并回滚；本阶段按用户决定改为可选云通道。
2. **Anthropic thinking 未支持**：第一版忽略 effort；Anthropic 只做普通识别，模型发现不展示思考强度。
3. **OpenAI/Anthropic 真机未验证**：当前真机只配置了 DeepSeek（OpenAI 兼容 Chat）；Responses/Anthropic 由 fake transport 单测覆盖，需用户提供对应 Key 后再做真机冒烟。
4. **`/models` 能力不统一**：部分中转不实现或返回空；已做 fallback + 手动模型/强度覆盖，能力声明并非永远准确（DeepSeek 声明不含 `none` 但实际支持）。
5. **自动裁剪是启发式**：只在横屏 COC 截图上工作，竖屏/异常自动回退整图；没有手动调框。
6. **花名册云通道已接入批量更新并经真机验证**（2026-11-05，vivo V2270A / Android 15）：9 张花名册截图 → 云端识别 → 50 行 CSV（含「小样，我就这样」引号名字、3 条重名 warning）→ 自动预览差异（新增 13 / 职位变更 7 / 移出 2 / 无变化 26）→「应用新名单」成功。截图见 `docs/screenshots/m4-roster-cloud.png`。
7. **隐私与费用**：截图上传给供应商；Key/费用由用户负责；Key 已出现在开发对话中，已提醒轮换。
8. **提示词完全自由编辑的风险**：关闭固定 JSON 契约或改坏格式会导致解析失败；UI 已有提示，最终以解析错误展示。
9. **APK 体积**：新增 INTERNET 与云端依赖后 debug 约 36.5MB；云模型不随包，体积主要由现有 Compose/依赖构成。
10. **测试连接** 1x1 图仅验证通路/模型/参数，不代表图片识别准确率。

---

## 5. 后续

1. ✅ 花名册云通道真机冒烟已完成（见第 4 节）；
2. OpenAI Responses/Anthropic 真机冒烟与思考预算（Anthropic）适配；
3. 云通道成本/用量展示（用户可填单价，不内置价格）；
4. M5 数据管理（CSV 全量导出、备份提醒/存储信息）、M6 原生能力。
