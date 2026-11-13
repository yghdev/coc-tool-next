#!/usr/bin/env node
/**
 * 截图/走查辅助工具（开发期用，不参与构建与发布）。
 *
 * 背景：README 的运行截图来自「装 release 包 → 导入样例 CSV → 逐页截图」的流程，
 * 全靠手点太慢，所以用 uiautomator dump + 按文本定位点击来自动化。
 *
 * 前置：adb 可用（ANDROID_HOME/platform-tools 或 PATH），设备/模拟器已连接，应用已安装。
 * 用法：
 *   node scripts/screenshots/ui-tool.js list                    # 列出当前界面上带文本的节点与中心坐标
 *   node scripts/screenshots/ui-tool.js find "<文本>" [--tap]    # 模糊匹配（text 或 content-desc）
 *   node scripts/screenshots/ui-tool.js findexact "<文本>"       # 精确匹配 text（文件选择器里区分同名项）
 *   node scripts/screenshots/ui-tool.js tap <x> <y>
 *   node scripts/screenshots/ui-tool.js shot <输出路径.png>
 *   node scripts/screenshots/ui-tool.js key <KEYCODE>
 *
 * 导入样例 CSV 的列序（PRD 7.x）：成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号
 * 注意：摧毁率是 0-100 的整数（不是 0.85 那种比例）；联赛只有 1 刀，第 5/7 列留空。
 */
const { execSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const ADB = process.env.ADB || 'adb';
const TMP_XML = path.join(process.env.TMPDIR || '/tmp', 'coc-ui-dump.xml');

function adb(args) {
  return execSync(ADB + ' ' + args, { encoding: 'utf8' });
}

function dump() {
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      execSync(ADB + ' shell uiautomator dump /sdcard/ui.xml', { stdio: 'ignore' });
      const xml = adb('shell cat /sdcard/ui.xml');
      if (xml.indexOf('<hierarchy') >= 0) return xml;
    } catch (e) {
      // 动画中 dump 偶发失败，重试即可
    }
  }
  throw new Error('uiautomator dump 连续失败：确认设备已解锁且界面稳定');
}

function nodes(xml) {
  const out = [];
  const re = /<node\b[^>]*>/g;
  let m;
  while ((m = re.exec(xml))) {
    const tag = m[0];
    const get = (key) => {
      const hit = new RegExp(key + '="([^"]*)"').exec(tag);
      return hit ? hit[1] : '';
    };
    const bounds = /bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/.exec(tag);
    if (!bounds) continue;
    const text = get('text');
    const desc = get('content-desc');
    if (!text && !desc) continue;
    out.push({
      text,
      desc,
      clickable: get('clickable') === 'true',
      x: Math.round((+bounds[1] + +bounds[3]) / 2),
      y: Math.round((+bounds[2] + +bounds[4]) / 2),
    });
  }
  return out;
}

function tap(x, y) {
  execSync(ADB + ' shell input tap ' + x + ' ' + y);
}

const [command, ...rest] = process.argv.slice(2);

if (command === 'list') {
  console.log(nodes(dump()).map((n, i) => i + ' | ' + JSON.stringify(n.text || n.desc) + ' | click=' + n.clickable + ' | (' + n.x + ',' + n.y + ')').join('\n'));
} else if (command === 'find' || command === 'findexact') {
  const needle = rest[0] || '';
  const matches = nodes(dump()).filter((n) => command === 'find'
    ? (n.text && n.text.indexOf(needle) >= 0) || (n.desc && n.desc.indexOf(needle) >= 0)
    : n.text === needle);
  console.log(matches.map((n) => JSON.stringify(n.text || n.desc) + ' click=' + n.clickable + ' (' + n.x + ',' + n.y + ')').join('\n') || 'NOT FOUND: ' + needle);
  if (rest.includes('--tap') && matches.length) {
    const target = matches.find((n) => n.clickable) || matches[0];
    tap(target.x, target.y);
    console.log('TAPPED (' + target.x + ',' + target.y + ')');
  }
} else if (command === 'tap') {
  tap(rest[0], rest[1]);
  console.log('tapped ' + rest[0] + ',' + rest[1]);
} else if (command === 'shot') {
  execSync(ADB + ' exec-out screencap -p > "' + rest[0] + '"', { shell: 'bash' });
  console.log('shot -> ' + rest[0] + ' (' + fs.statSync(rest[0]).size + ' bytes)');
} else if (command === 'key') {
  execSync(ADB + ' shell input keyevent ' + rest[0]);
  console.log('key ' + rest[0]);
} else {
  console.log('用法：list | find <文本> [--tap] | findexact <文本> [--tap] | tap <x> <y> | shot <路径> | key <KEYCODE>');
  process.exitCode = 1;
}
