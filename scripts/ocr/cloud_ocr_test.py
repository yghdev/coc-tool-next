#!/usr/bin/env python3
"""云端 OCR 测试脚本（DeepSeek 官方 / Qwen DashScope），仅供本地评测，不进入 App。

示例：
  # 1) 先任选一种方式放 Key（不要写进仓库/命令历史）
  export OCR_API_KEY=sk-...
  # 或
  printf '%s' 'sk-...' > ~/.config/cocwar/ocr_key && chmod 600 ~/.config/cocwar/ocr_key

  # 2) 单张图，看识别 JSON + 耗时/token
  python3 scripts/ocr/cloud_ocr_test.py --provider deepseek --image \
    Material/war-1/shots/Screenshot_20261104_212559_com.tencent.tmgp.supercell.clashofclans.jpg \
    --effort low

  # 3) 一整组 7 张滚动图，自动对比人工 CSV
  python3 scripts/ocr/cloud_ocr_test.py --provider deepseek --group war-1 --effort low
  python3 scripts/ocr/cloud_ocr_test.py --provider qwen --group war-2

  # 4) 花名册 9 张图
  python3 scripts/ocr/cloud_ocr_test.py --provider qwen --group Roster

依赖：Python 3.10+、Pillow（图片压缩）。只访问 --base-url 指定的接口。
"""
from __future__ import annotations

import argparse
import base64
import csv
import difflib
import getpass
import io
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from dataclasses import dataclass, field
from pathlib import Path

try:
    from PIL import Image
except ImportError:
    print("缺少 Pillow：python3 -m pip install pillow", file=sys.stderr)
    raise SystemExit(2)

ROOT = Path(__file__).resolve().parents[2]
MATERIAL = ROOT / "Material"


@dataclass
class Profile:
    name: str
    base_url: str
    model: str
    default_effort: str | None = None


PROFILES: dict[str, Profile] = {
    "deepseek": Profile(
        name="deepseek",
        base_url="https://api.deepseek.com/chat/completions",
        model="deepseek-flash",
        default_effort="low",
    ),
    "qwen": Profile(
        name="qwen",
        base_url="https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
        model="qwen3.5-omni-plus",
        default_effort=None,
    ),
}

IMAGE_SUFFIXES = {".jpg", ".jpeg", ".png", ".webp"}
KEY_PATHS = [
    Path.home() / ".config" / "cocwar" / "ocr_key",
    Path.home() / ".config" / "cocwar" / "qwen_key",
]


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="云端 OCR 测试（DeepSeek / Qwen）")
    parser.add_argument("--provider", choices=sorted(PROFILES), default="deepseek")
    parser.add_argument("--base-url", help="覆盖接口地址（OpenAI 兼容 chat/completions）")
    parser.add_argument("--model", help="覆盖模型名")
    parser.add_argument("--image", help="只测一张图片")
    parser.add_argument("--group", help="测试 Material/<group>/shots 下一整组，如 war-1 / war-2 / Roster")
    parser.add_argument("--effort", choices=["none", "low", "high", "max"], help="DeepSeek reasoning 档位")
    parser.add_argument("--max-tokens", type=int, default=0, help="0 = 不传 max_tokens（默认）")
    parser.add_argument("--temperature", type=float, default=0.0)
    parser.add_argument("--timeout", type=float, default=900.0)
    parser.add_argument("--api-key-file", type=Path, help="Key 文件路径；默认读环境变量或 ~/.config/cocwar/ocr_key")
    parser.add_argument("--expected", type=Path, help="人工 CSV；默认按 group 自动找")
    parser.add_argument("--out-dir", type=Path, default=MATERIAL / "ocr-test-output")
    return parser.parse_args()


def load_key(args: argparse.Namespace) -> str:
    key = os.environ.get("OCR_API_KEY") or os.environ.get("DASHSCOPE_API_KEY") or os.environ.get("DEEPSEEK_API_KEY")
    if not key:
        candidates = ([args.api_key_file] if args.api_key_file else []) + KEY_PATHS
        for path in candidates:
            if path and path.is_file():
                key = path.read_text(encoding="utf-8").strip()
                break
    if not key and sys.stdin.isatty():
        key = getpass.getpass("请输入 API Key（不会回显）: ").strip()
    if not key:
        print(
            "未找到 Key。请设置 OCR_API_KEY 环境变量，或写入 ~/.config/cocwar/ocr_key，"
            "或使用 --api-key-file。不要把 Key 提交到仓库。",
            file=sys.stderr,
        )
        raise SystemExit(2)
    return key


def image_data_uri(path: Path, max_side: int = 1400) -> str:
    image = Image.open(path).convert("RGB")
    image.thumbnail((max_side, max_side), Image.LANCZOS)
    buffer = io.BytesIO()
    image.save(buffer, format="JPEG", quality=84, optimize=True)
    encoded = base64.b64encode(buffer.getvalue()).decode()
    return "data:image/jpeg;base64," + encoded


def read_roster() -> list[str]:
    path = MATERIAL / "Roster" / "Roster.csv"
    if not path.is_file():
        return []
    with path.open(encoding="utf-8-sig") as handle:
        return [row["名字"] for row in csv.DictReader(handle) if row.get("名字")]


def war_prompt(image_count: int, roster: list[str], single: bool) -> str:
    scope = "这一张截图里完整可见的成员行" if single else f"{image_count} 张连续滚动截图（内容有重叠，请合并去重，按 rank 升序）"
    return f"""你在把《部落冲突》部落战页面截图转录成结构化 JSON。请处理{scope}。

只输出 JSON，不要 Markdown、不要解释：
{{"rows":[{{"rank":1,"name":"成员名","totalStars":6,
  "attacks":[{{"destruction":100,"opponentRank":22,"rawStars":3}},
             {{"destruction":100,"opponentRank":24,"rawStars":3}}]}}]}}

规则：
- name 优先从以下在册名单中精确匹配（允许纠正近形字、尾部图标误识别）：{"、".join(roster)}
- totalStars 抄成员行右侧金色框里的游戏显示值，0–6；不要用逐刀星数相加。
- 每次进攻取「第1次进攻」/「第2次进攻」的摧毁率与对手序号；「未使用」输出 destruction=0、opponentRank=null、rawStars=null；看不清用 -1。
- 同一 rank 只输出一行，按 rank 升序。"""


def roster_prompt(image_count: int, roster: list[str], single: bool) -> str:
    scope = "这一张截图" if single else f"{image_count} 张连续滚动截图（内容有重叠，请合并去重）"
    return f"""你在把《部落冲突》部落成员列表截图转录成 JSON。请处理{scope}。

只输出 JSON，不要 Markdown、不要解释：
{{"members":[{{"name":"名字","role":"首领/副首领/长老/成员"}}]}}

name 优先与以下已知名单精确匹配（允许纠正近形字、尾部图标误识别）：
{"、".join(roster)}"""


def extract_json(text: str) -> dict:
    text = (text or "").strip()
    fenced = re.search(r"```(?:json)?\s*(\{.*\})\s*```", text, re.S)
    if fenced:
        text = fenced.group(1)
    start, end = text.find("{"), text.rfind("}")
    if start < 0 or end <= start:
        raise ValueError(f"模型没有返回 JSON：{text[:500]}")
    candidate = text[start : end + 1]
    # 兼容漏写行对象开头 "{" 的情况：...]}, "rank":8,...
    repaired = re.sub(r'\]\}\s*,\s*"rank"', ']},{"rank"', candidate)
    for body in (candidate, repaired):
        try:
            return json.loads(body)
        except json.JSONDecodeError:
            continue
    raise ValueError(f"JSON 无法解析：{candidate[:500]}")


def call_api(
    args: argparse.Namespace,
    profile: Profile,
    key: str,
    images: list[Path],
    prompt: str,
) -> tuple[str, dict, float]:
    content: list[dict] = [{"type": "text", "text": prompt}]
    for image in images:
        content.append({"type": "image_url", "image_url": {"url": image_data_uri(image)}})
    payload: dict = {
        "model": args.model or profile.model,
        "messages": [{"role": "user", "content": content}],
        "temperature": args.temperature,
    }
    if args.max_tokens > 0:
        payload["max_tokens"] = args.max_tokens
    effort = args.effort or profile.default_effort
    if effort:
        payload["reasoning_effort"] = effort
    request = urllib.request.Request(
        args.base_url or profile.base_url,
        data=json.dumps(payload).encode(),
        headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
        method="POST",
    )
    print(
        f"→ provider={profile.name} model={payload['model']} images={len(images)} "
        f"effort={effort or '-'} max_tokens={args.max_tokens or '不传'}",
        flush=True,
    )
    started = time.time()
    try:
        with urllib.request.urlopen(request, timeout=args.timeout) as response:
            data = json.loads(response.read().decode())
    except urllib.error.HTTPError as error:
        body = error.read().decode(errors="replace")
        print(f"HTTP {error.code}: {body[:1200]}", file=sys.stderr)
        raise SystemExit(1)
    except urllib.error.URLError as error:
        print(f"网络错误：{error}", file=sys.stderr)
        raise SystemExit(1)
    elapsed = time.time() - started
    choice = data["choices"][0]
    message = choice.get("message") or {}
    reasoning = message.get("reasoning_content") or ""
    content_text = message.get("content") or ""
    if isinstance(content_text, list):
        content_text = "".join(
            part.get("text", "") for part in content_text if isinstance(part, dict)
        )
    usage = data.get("usage") or {}
    details = usage.get("completion_tokens_details") or {}
    print(
        f"← {elapsed:.1f}s finish={choice.get('finish_reason')} "
        f"tokens: in={usage.get('prompt_tokens')} out={usage.get('completion_tokens')} "
        f"reasoning={details.get('reasoning_tokens')} total={usage.get('total_tokens')}",
        flush=True,
    )
    print(f"reasoning_chars={len(reasoning)} content_chars={len(content_text)}", flush=True)
    return content_text, data, elapsed


def normalize_name(value: object) -> str:
    text = re.sub(r"[^\u4e00-\u9fffA-Za-z0-9？?，,.、_\-]", "", str(value or ""))
    return text.rstrip("目自信用")


def fuzzy_name(name: str, roster: list[str]) -> str:
    if name in roster:
        return name
    best = max(
        roster,
        key=lambda candidate: difflib.SequenceMatcher(None, name, candidate).ratio(),
        default=name,
    )
    ratio = difflib.SequenceMatcher(None, name, best).ratio()
    return best if ratio >= 0.5 else name


def compare_war(parsed: dict, expected_path: Path, roster: list[str]) -> None:
    expected = {}
    with expected_path.open(encoding="utf-8-sig") as handle:
        for row in csv.DictReader(handle):
            expected[int(row["排名"])] = row
    actual = {}
    for row in parsed.get("rows") or []:
        try:
            actual[int(row.get("rank", 0))] = row
        except (TypeError, ValueError):
            continue
    name_exact = name_fuzzy = stars = attack_ok = attack_total = 0
    print("\n排名 | 期望姓名 | 识别姓名 | 期望星 | 识别星 | 期望进攻 | 识别进攻")
    print("---|---|---|---|---|---|---")
    for rank in range(1, len(expected) + 1):
        exp = expected[rank]
        got = actual.get(rank) or {}
        name = normalize_name(got.get("name", ""))
        exp_name = exp["成员名"]
        fixed = fuzzy_name(name, roster)
        name_exact += int(name == exp_name)
        name_fuzzy += int(fixed == exp_name)
        exp_stars = int(exp["总星数"])
        got_stars = got.get("totalStars")
        stars += int(str(got_stars) == str(exp_stars))
        attack_cols = [key for key in exp if key.startswith("进攻") and "摧毁率" in key]
        attacks = got.get("attacks") or []
        exp_attacks = [int(exp[key]) for key in attack_cols]
        got_attacks = []
        for attack in attacks[: len(exp_attacks)]:
            try:
                got_attacks.append(int(attack.get("destruction")))
            except (TypeError, ValueError):
                got_attacks.append(None)
        attack_total += len(exp_attacks)
        attack_ok += sum(1 for index, value in enumerate(exp_attacks) if index < len(got_attacks) and got_attacks[index] == value)
        if rank <= 12 or name != exp_name or str(got_stars) != str(exp_stars):
            print(
                f"{rank} | {exp_name} | {name} | {exp_stars} | {got_stars} | "
                f"{exp_attacks} | {got_attacks}",
            )
    total = len(expected)
    print(
        f"\n行召回 {len(actual)}/{total} | 姓名原样 {name_exact}/{total} ({name_exact / total:.1%}) "
        f"| 姓名+花名册 {name_fuzzy}/{total} ({name_fuzzy / total:.1%}) "
        f"| 总星数 {stars}/{total} ({stars / total:.1%}) "
        f"| 进攻 {attack_ok}/{attack_total} ({attack_ok / attack_total:.1%})",
    )


def compare_roster(parsed: dict, expected_path: Path) -> None:
    expected = {}
    with expected_path.open(encoding="utf-8-sig") as handle:
        for row in csv.DictReader(handle):
            expected[normalize_name(row["名字"])] = row["职位"]
    actual = {}
    for member in parsed.get("members") or []:
        name = normalize_name(member.get("name", ""))
        if name:
            actual[name] = member.get("role", "")
    name_ok = sum(1 for name in expected if name in actual)
    role_ok = sum(1 for name, role in expected.items() if actual.get(name) == role)
    print(f"\n行召回 {len(actual)}/{len(expected)} | 姓名 {name_ok}/{len(expected)} "
          f"({name_ok / len(expected):.1%}) | 职位 {role_ok}/{len(expected)} ({role_ok / len(expected):.1%})")
    missing = [name for name in expected if name not in actual]
    if missing:
        print("缺失/错名：", "、".join(missing[:10]))


def main() -> None:
    args = parse_args()
    if args.image and args.group:
        print("--image 和 --group 只能选一个", file=sys.stderr)
        raise SystemExit(2)
    if not args.image and not args.group:
        args.group = "war-1"
    profile = PROFILES[args.provider]
    key = load_key(args)
    roster = read_roster()
    is_roster = args.group == "Roster" or (args.expected and args.expected.name.lower() == "roster.csv")
    if args.image:
        images = [Path(args.image)]
        single = True
        group = args.image
    else:
        images = sorted(
            [path for path in (MATERIAL / args.group / "shots").iterdir() if path.suffix.lower() in IMAGE_SUFFIXES]
        )
        if not images:
            print(f"找不到图片：{MATERIAL / args.group / 'shots'}", file=sys.stderr)
            raise SystemExit(2)
        single = False
        group = args.group
    prompt = (
        roster_prompt(len(images), roster, single)
        if is_roster
        else war_prompt(len(images), roster, single)
    )
    print(f"图片 {len(images)} 张：{[path.name for path in images]}")
    content, data, elapsed = call_api(args, profile, key, images, prompt)
    if not content.strip():
        print(
            "模型没有输出最终 content（可能全部 token 被 reasoning 吃掉）。"
            "可降低 --effort 或设置 --max-tokens 后重试；原始响应见输出目录。",
            file=sys.stderr,
        )
    try:
        parsed = extract_json(content)
    except ValueError as error:
        print(error, file=sys.stderr)
        parsed = None
    args.out_dir.mkdir(parents=True, exist_ok=True)
    stamp = time.strftime("%Y%m%d-%H%M%S")
    raw_path = args.out_dir / f"{stamp}-{profile.name}-{group.replace('/', '_')}.json"
    raw_path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"\n原始响应已保存：{raw_path}")
    if parsed is not None:
        print("\n解析后的 JSON：")
        print(json.dumps(parsed, ensure_ascii=False, indent=2)[:4000])
        expected_path = args.expected
        if expected_path is None and not args.image:
            candidate = MATERIAL / args.group / f"{args.group}.csv"
            if candidate.is_file():
                expected_path = candidate
        if expected_path and expected_path.is_file():
            if is_roster:
                compare_roster(parsed, expected_path)
            else:
                compare_war(parsed, expected_path, roster)
        elif not args.image:
            print("\n未找到人工 CSV，只输出识别结果，不做准确率对比。", file=sys.stderr)
    print(f"\n耗时 {elapsed:.1f}s；token 与费用见上方 usage / 服务商账单。")


if __name__ == "__main__":
    main()
