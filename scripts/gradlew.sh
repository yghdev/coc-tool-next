#!/usr/bin/env bash
# 统一 Gradle 入口（WSL / Linux 主入口；Windows 原生入口见 scripts/gradlew.ps1）：
#  1) 固定工具链：默认 JDK 21 / Android SDK 只在对应目录真实存在时采用，
#     否则一律沿用调用者的 JAVA_HOME / ANDROID_HOME（不再硬编码失效路径）；
#  2) 用 flock 串行化构建 —— 多个 Gradle/Kotlin daemon 并发会互相抢内存把机器拖入 swap；
#     没有 flock 的环境（如 Git for Windows 的 bash）降级为不加锁，只打印一行警告。
#
# 用法：scripts/gradlew.sh :app:testDebugUnitTest
set -euo pipefail

cd "$(dirname "$0")/.."

# 可选的本机工具链位置：默认不设置，完全沿用调用者的 JAVA_HOME / ANDROID_HOME。
# 需要固定版本时，在本地环境导出这两个变量即可（不要写死个人路径）。
DEFAULT_JAVA_HOME="${COC_JAVA_HOME:-}"
DEFAULT_ANDROID_HOME="${COC_ANDROID_HOME:-}"

# 默认工具链仅在目录存在时采用，避免把失效的 WSL 路径强加给调用者
if [ -z "${JAVA_HOME:-}" ] && [ -d "$DEFAULT_JAVA_HOME" ]; then
  export JAVA_HOME="$DEFAULT_JAVA_HOME"
fi
if [ -z "${ANDROID_HOME:-}" ] && [ -d "$DEFAULT_ANDROID_HOME" ]; then
  export ANDROID_HOME="$DEFAULT_ANDROID_HOME"
fi
if [ -z "${ANDROID_SDK_ROOT:-}" ] && [ -n "${ANDROID_HOME:-}" ]; then
  export ANDROID_SDK_ROOT="$ANDROID_HOME"
fi

if [ -z "${JAVA_HOME:-}" ]; then
  echo "警告：未设置 JAVA_HOME，且默认 JDK 目录不存在（$DEFAULT_JAVA_HOME），将使用 PATH 上的 java。" >&2
fi

LOCK_FILE="${COC_GRADLE_LOCK:-/tmp/coc-tool-gradle.lock}"
if command -v flock >/dev/null 2>&1; then
  exec flock -w 2400 "$LOCK_FILE" ./gradlew "$@"
fi

echo "警告：未找到 flock，跳过构建串行化（并发构建可能互相抢内存）；需要加锁请安装 util-linux。" >&2
exec ./gradlew "$@"
