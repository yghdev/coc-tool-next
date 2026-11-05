# 云端 OCR 本地测试脚本

只用于本地评测，不进入 App。支持 DeepSeek 官方与 Qwen DashScope 两个 OpenAI 兼容接口。

## 准备

```bash
python3 -m pip install pillow
```

Key 不要写进仓库/命令历史，任选一种：

```bash
export OCR_API_KEY=sk-...
# 或
mkdir -p ~/.config/cocwar
printf '%s' 'sk-...' > ~/.config/cocwar/ocr_key
chmod 600 ~/.config/cocwar/ocr_key
```

## 常用命令

```bash
# 单张图：看识别结果、耗时、token
python3 scripts/ocr/cloud_ocr_test.py \
  --provider deepseek \
  --image Material/war-1/shots/Screenshot_20261104_212559_com.tencent.tmgp.supercell.clashofclans.jpg \
  --effort low

# 一整组 7 张滚动图 + 自动对比人工 CSV
python3 scripts/ocr/cloud_ocr_test.py --provider deepseek --group war-1 --effort none

# Qwen（默认 qwen3.5-omni-plus）
python3 scripts/ocr/cloud_ocr_test.py --provider qwen --group war-2

# 花名册（9 张）
python3 scripts/ocr/cloud_ocr_test.py --provider qwen --group Roster
```

## 参数

- `--provider deepseek|qwen`
- `--base-url` / `--model`：覆盖默认接口与模型
- `--effort low|high|max`：DeepSeek reasoning 档位；Qwen 不使用
- `--max-tokens 0`（默认）：不传上限；>0 时传上限
- `--image` 或 `--group`
- `--expected`：指定人工 CSV；group 模式默认找 `Material/<group>/<group>.csv`
- `--out-dir`：原始响应保存目录，默认 `Material/ocr-test-output/`

## 输出

- 请求的 model / 图片数 / effort / max_tokens；
- 耗时、`prompt/completion/reasoning/total tokens`、finish_reason；
- 解析后的 JSON；
- 与人工 CSV 对比：行召回、姓名原样/花名册纠正后、总星数、进攻摧毁率，以及差异行；
- 原始响应 JSON 落到 `Material/ocr-test-output/`。

Key 不会打印；`Material/` 已在 `.gitignore` 中。
