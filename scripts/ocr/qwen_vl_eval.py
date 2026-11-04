#!/usr/bin/env python3
"""Qwen-VL-Max OCR 准确率评测（仅开发期使用，不进入 App）。

用法（不要把 Key 写进命令历史/仓库）：
  mkdir -p ~/.config/cocwar && printf '%s' 'sk-你的key' > ~/.config/cocwar/qwen_key && chmod 600 ~/.config/cocwar/qwen_key
  python3 scripts/ocr/qwen_vl_eval.py

或：
  DASHSCOPE_API_KEY=... python3 scripts/ocr/qwen_vl_eval.py

依赖：Python 3.10+ / Pillow（仅本地图片压缩）。不访问除 DashScope 之外的任何网络。
"""
from __future__ import annotations

import base64
import csv
import difflib
import io
import json
import os
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
MATERIAL = ROOT / "Material"
BASE_URL = os.environ.get(
    "QWEN_BASE_URL",
    "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
)
MODEL = os.environ.get("QWEN_MODEL", "qwen-vl-max-latest")
KEY_PATHS = [
    Path.home() / ".config" / "cocwar" / "qwen_key",
    ROOT / "Material" / ".qwen_key",
]


def read_key() -> str:
    env = os.environ.get("DASHSCOPE_API_KEY") or os.environ.get("QWEN_API_KEY")
    if env:
        return env.strip()
    for path in KEY_PATHS:
        if path.is_file():
            return path.read_text(encoding="utf-8").strip()
    print(
        "未找到 Key。请任选一种方式（不要把 Key 发到对话里）：\n"
        "  export DASHSCOPE_API_KEY=...\n"
        "  或 mkdir -p ~/.config/cocwar && printf '%s' 'sk-...' > ~/.config/cocwar/qwen_key\n",
        file=sys.stderr,
    )
    sys.exit(2)


def image_data_uri(path: Path, max_side: int = 1400) -> str:
    image = Image.open(path).convert("RGB")
    image.thumbnail((max_side, max_side), Image.LANCZOS)
    buf = io.BytesIO()
    image.save(buf, format="JPEG", quality=82, optimize=True)
    return "data:image/jpeg;base64," + base64.b64encode(buf.getvalue()).decode()


def read_roster() -> list[str]:
    path = MATERIAL / "Roster" / "Roster.csv"
    if not path.is_file():
        return []
    with path.open(encoding="utf-8-sig") as f:
        return [row["名字"] for row in csv.DictReader(f) if row.get("名字")]


def build_prompt(roster: list[str], image_count: int) -> str:
    names = "、".join(roster)
    return f"""你在把《部落冲突》部落战页面截图转录成结构化数据。共有 {image_count} 张连续滚动截图，
它们来自同一场部落战，内容有重叠。请合并去重，按排名 1..N 输出每位成员一行。

只输出 JSON（不要 Markdown 代码块、不要解释），格式：
{{
  "rows": [
    {{"rank": 1, "name": "成员名", "totalStars": 6,
      "attacks": [
        {{"destruction": 100, "opponentRank": 22, "rawStars": 3}},
        {{"destruction": 100, "opponentRank": 24, "rawStars": 3}}
      ]}}
  ]
}}

规则：
- name 优先从以下在册名单中精确匹配（允许纠正近形字/尾部图标误识别）：{names}
- 总星数 totalStars 必须抄该成员右侧金色框里的游戏显示值，0~6；不要用逐刀星数相加。
- 每次进攻取行内「第1次进攻/第2次进攻」对应的摧毁率（0~100）与对手序号（前面的数字）；「未使用」输出 destruction=0, opponentRank=null, rawStars=null。
- 看不清的数值用 -1；不要编造。
- 同一 rank 只输出一行；按 rank 升序。"""


def qwen_call(images: list[Path], roster: list[str]) -> tuple[str, dict]:
    key = read_key()
    content: list[dict] = [{"type": "text", "text": build_prompt(roster, len(images))}]
    for image in images:
        content.append({"type": "image_url", "image_url": {"url": image_data_uri(image)}})
    payload = {
        "model": MODEL,
        "messages": [{"role": "user", "content": content}],
        "temperature": 0,
        "max_tokens": 4096,
    }
    request = urllib.request.Request(
        BASE_URL,
        data=json.dumps(payload).encode(),
        headers={
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=300) as response:
            data = json.loads(response.read().decode())
    except urllib.error.HTTPError as error:
        body = error.read().decode(errors="replace")
        raise RuntimeError(f"HTTP {error.code}: {body[:800]}") from error
    message = data["choices"][0]["message"]["content"]
    if isinstance(message, list):
        message = "".join(part.get("text", "") for part in message if isinstance(part, dict))
    return str(message), data


def extract_json(text: str) -> dict:
    text = text.strip()
    fenced = re.search(r"```(?:json)?\s*(\{.*\})\s*```", text, re.S)
    if fenced:
        text = fenced.group(1)
    start, end = text.find("{"), text.rfind("}")
    if start < 0 or end <= start:
        raise ValueError(f"模型没有返回 JSON：{text[:500]}")
    return json.loads(text[start : end + 1])


def normalize_name(name: str) -> str:
    name = re.sub(r"[^\u4e00-\u9fffA-Za-z0-9？?，,.、_\-]", "", str(name or ""))
    return name.rstrip("目自信用")


def war_metrics(group: str, images: list[Path], expected_path: Path, roster: list[str]) -> dict:
    raw, _ = qwen_call(images, roster)
    parsed = extract_json(raw)
    rows = parsed.get("rows") or []
    expected: dict[int, dict] = {}
    with expected_path.open(encoding="utf-8-sig") as f:
        for row in csv.DictReader(f):
            expected[int(row["排名"])] = row
    actual = {int(row.get("rank", 0)): row for row in rows if row.get("rank")}
    total = len(expected)
    name_exact = stars_exact = attack_ok = attack_total = 0
    mismatches = []
    for rank in range(1, total + 1):
        exp = expected[rank]
        act = actual.get(rank)
        if act is None:
            mismatches.append((rank, "MISSING", "", ""))
            attack_total += 2
            continue
        name = normalize_name(act.get("name", ""))
        exp_name = exp["成员名"]
        if name == exp_name:
            name_exact += 1
        else:
            ratio = difflib.SequenceMatcher(None, name, exp_name).ratio()
            mismatches.append((rank, exp_name, name, f"sim={ratio:.2f}"))
        try:
            if int(act.get("totalStars", -99)) == int(exp["总星数"]):
                stars_exact += 1
        except (TypeError, ValueError):
            pass
        expected_atk = [int(exp["进攻1摧毁率"]), int(exp["进攻2摧毁率"])]
        act_atk = act.get("attacks") or []
        for index in range(2):
            attack_total += 1
            try:
                destruction = int(act_atk[index].get("destruction"))
            except (IndexError, TypeError, ValueError):
                destruction = None
            if destruction == expected_atk[index]:
                attack_ok += 1
    return {
        "group": group,
        "raw": raw,
        "rows_expected": total,
        "rows_actual": len(actual),
        "name_exact": name_exact,
        "name_pct": name_exact / total if total else 0,
        "stars_exact": stars_exact,
        "stars_pct": stars_exact / total if total else 0,
        "attack_exact": attack_ok,
        "attack_pct": attack_ok / attack_total if attack_total else 0,
        "mismatches": mismatches[:12],
    }


def roster_metrics() -> dict:
    images = sorted((MATERIAL / "Roster" / "shots").glob("*.jpg"))
    roster = read_roster()
    prompt = f"""你会收到 {len(images)} 张《部落冲突》部落成员列表的连续滚动截图，内容有重叠。
请合并去重，按截图顺序输出全部在册成员，只输出 JSON：
{{"members":[{{"name":"名字","role":"首领/副首领/长老/成员"}}]}}
姓名优先与以下已知名单精确匹配，允许纠正近形字和尾部图标误识别：{"、".join(roster)}"""
    key = read_key()
    content = [{"type": "text", "text": prompt}]
    for image in images:
        content.append({"type": "image_url", "image_url": {"url": image_data_uri(image)}})
    payload = {
        "model": MODEL,
        "messages": [{"role": "user", "content": content}],
        "temperature": 0,
        "max_tokens": 4096,
    }
    request = urllib.request.Request(
        BASE_URL,
        data=json.dumps(payload).encode(),
        headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(request, timeout=300) as response:
        data = json.loads(response.read().decode())
    raw = data["choices"][0]["message"]["content"]
    if isinstance(raw, list):
        raw = "".join(part.get("text", "") for part in raw if isinstance(part, dict))
    parsed = extract_json(str(raw))
    members = parsed.get("members") or []
    expected = {}
    with (MATERIAL / "Roster" / "Roster.csv").open(encoding="utf-8-sig") as f:
        for row in csv.DictReader(f):
            expected[normalize_name(row["名字"])] = row["职位"]
    actual = {normalize_name(m.get("name", "")): m.get("role", "") for m in members}
    name_exact = sum(1 for name in expected if name in actual)
    role_exact = sum(1 for name, role in expected.items() if actual.get(name) == role)
    return {
        "group": "Roster",
        "raw": str(raw),
        "rows_expected": len(expected),
        "rows_actual": len(actual),
        "name_exact": name_exact,
        "name_pct": name_exact / len(expected) if expected else 0,
        "role_exact": role_exact,
        "role_pct": role_exact / len(expected) if expected else 0,
    }


def main() -> None:
    output_dir = MATERIAL / "ocr-eval"
    output_dir.mkdir(parents=True, exist_ok=True)
    results = []
    for group, expected_file in [("war-1", "war-1.csv"), ("war-2", "war-2.csv")]:
        images = sorted((MATERIAL / group / "shots").glob("*.jpg"))
        print(f"[{group}] 发送 {len(images)} 张图给 {MODEL} ...", flush=True)
        result = war_metrics(
            group,
            images,
            MATERIAL / group / expected_file,
            read_roster(),
        )
        results.append(result)
        (output_dir / f"{group}.json").write_text(result["raw"], encoding="utf-8")
        print(
            f"[{group}] rows {result['rows_actual']}/{result['rows_expected']} "
            f"name {result['name_pct']:.1%} stars {result['stars_pct']:.1%} "
            f"attack {result['attack_pct']:.1%}"
        )
        for item in result["mismatches"]:
            print("   ", item)
    print("[Roster] 发送花名册截图 ...", flush=True)
    roster = roster_metrics()
    results.append(roster)
    (output_dir / "roster.json").write_text(roster["raw"], encoding="utf-8")
    print(
        f"[Roster] rows {roster['rows_actual']}/{roster['rows_expected']} "
        f"name {roster['name_pct']:.1%} role {roster['role_pct']:.1%}"
    )
    (output_dir / "summary.json").write_text(
        json.dumps(results, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    print(f"\n原始输出与汇总已保存到 {output_dir}")


if __name__ == "__main__":
    main()
