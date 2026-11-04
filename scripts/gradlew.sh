#!/usr/bin/env bash
# 统一 Gradle 入口：
#  1) 固定 JDK 21 / Android SDK（不依赖调用者的 shell 环境）；
#  2) 用 flock 串行化构建 —— 本机只有 7.4 GiB 内存，多个 Gradle/Kotlin daemon 并发会把机器拖入 swap。
#
# 用法：scripts/gradlew.sh :app:testDebugUnitTest
set -euo pipefail

cd "$(dirname "$0")/.."

export JAVA_HOME="${JAVA_HOME:-/home/flechazo/projects/coc-tool/.toolchain/jdk-21}"
export ANDROID_HOME="${ANDROID_HOME:-/home/flechazo/projects/coc-tool/.toolchain/android-sdk}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"

LOCK_FILE="${COC_GRADLE_LOCK:-/tmp/coc-tool-gradle.lock}"
exec flock -w 2400 "$LOCK_FILE" ./gradlew "$@"
