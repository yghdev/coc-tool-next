# 统一 Gradle 入口（Windows / PowerShell 7）—— scripts/gradlew.sh 的 Windows 等价版：
#  1) 固定 JDK 21 / Android SDK（不依赖调用者的会话环境，可用同名环境变量覆盖）；
#  2) 用独占锁文件串行化构建（等价 gradlew.sh 的 flock）—— 本机 15 GiB 内存，
#     多个 Gradle / Kotlin daemon 并发会互相抢内存把机器拖入 swap；
#  3) 参数原样透传给 gradlew.bat，退出码透传（失败非 0 退出）。
#
# 用法（在仓库任意目录执行都可以，脚本会自己切到仓库根）——两种写法都可用：
#   pwsh -NoProfile -File scripts\gradlew.ps1 :app:assembleDebug      # 非交互 / 批处理 / CI
#   scripts\gradlew.ps1 :app:assembleDebug                            # 已在 PowerShell 会话内：相对路径直接调用
#   .\scripts\gradlew.ps1 :app:testDebugUnitTest --stacktrace         # 冒号开头的任务名按字面透传，不需要加引号
#
# 说明：
#  - 冒号开头的任务名（:app:xxx）、--xxx 选项、-Pxxx=yyy 都原样传给 gradlew.bat；空参调用只打印用法。
#  - PowerShell 把 `--` 当作「参数结束」标记并吞掉，不要用 `--` 分隔，直接写任务名 / 选项即可。
#  - 可覆盖的环境变量：JAVA_HOME / ANDROID_HOME / ANDROID_SDK_ROOT / COC_GRADLE_LOCK（锁文件路径）。
#  - 若执行策略拦下 .ps1：pwsh -NoProfile -ExecutionPolicy Bypass -File scripts\gradlew.ps1 <任务>
#  - WSL / Linux 仍用 scripts/gradlew.sh（Windows 与 WSL 各自串行化各自的构建，不要同时跑同一份工程）。

#Requires -Version 7.0

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
# gradle 失败是「构建结果」，不是脚本异常：退出码自己判断，别被 PS 的 NativeCommand 错误行为提前打断
if (Test-Path variable:PSNativeCommandUseErrorActionPreference) {
    $PSNativeCommandUseErrorActionPreference = $false
}

# ---------- 1) 仓库根：以脚本自身位置为准，不依赖调用者的 cwd ----------
$scriptDir = $PSScriptRoot.TrimEnd('\', '/')
$repoRoot = [System.IO.Path]::GetDirectoryName($scriptDir)
if (-not $repoRoot) {
    Write-Host "错误：无法从脚本位置解析仓库根（PSScriptRoot=$PSScriptRoot）。" -ForegroundColor Red
    exit 1
}
$gradlewBat = Join-Path $repoRoot 'gradlew.bat'
if (-not (Test-Path -LiteralPath $gradlewBat -PathType Leaf)) {
    Write-Host "错误：找不到 $gradlewBat —— 请把本脚本放在仓库的 scripts\ 目录下。" -ForegroundColor Red
    exit 1
}
Set-Location -LiteralPath $repoRoot

# ---------- 2) 工具链：完全由调用者的环境变量决定 ----------
# 需要固定 JDK / SDK 时，请自行导出 JAVA_HOME / ANDROID_HOME；
# 脚本不写死任何个人机器路径，保证换机器与 CI 行为一致。
if ($env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME }
if (-not $env:JAVA_HOME) {
    Write-Host "错误：未设置 JAVA_HOME。请指向 JDK 21（例如 setx JAVA_HOME \"C:\\Program Files\\Java\\jdk-21\"）。" -ForegroundColor Red
    exit 1
}

$javaHome = $env:JAVA_HOME.Trim().TrimEnd('\', '/')
$javaBin = Join-Path $javaHome 'bin'
if (-not (Test-Path -LiteralPath (Join-Path $javaBin 'javac.exe') -PathType Leaf)) {
    Write-Host "错误：JAVA_HOME=$javaHome 不是可用的 JDK（缺少 bin\javac.exe）；可用环境变量 JAVA_HOME 指向 JDK 21。" -ForegroundColor Red
    exit 1
}
$env:JAVA_HOME = $javaHome

if (-not (Test-Path -LiteralPath $env:ANDROID_HOME -PathType Container)) {
    Write-Host "警告：ANDROID_HOME=$($env:ANDROID_HOME) 目录不存在；若已在 local.properties 指定 sdk.dir 可忽略，否则 Gradle 会报 SDK 路径错误。" -ForegroundColor Yellow
}

# 把 JDK 的 bin 提到 PATH 最前，并去掉重复项（同一会话反复调用不会把 PATH 越撑越长）
$javaBinKey = $javaBin.TrimEnd('\', '/')
$currentPath = if ($env:PATH) { $env:PATH } else { '' }
$pathParts = @($currentPath -split ';' | Where-Object { $_ -and ($_.TrimEnd('\', '/') -ine $javaBinKey) })
$env:PATH = (@($javaBin) + $pathParts) -join ';'

if ($args.Count -eq 0) {
    Write-Host '用法：pwsh -NoProfile -File scripts\gradlew.ps1 <任务> [选项...]'
    Write-Host '示例：scripts\gradlew.ps1 :app:assembleDebug        # 构建 Debug APK'
    Write-Host '      scripts\gradlew.ps1 :app:testDebugUnitTest    # JVM 单测 + Robolectric 数据库测试'
    exit 1
}

# ---------- 3) 串行化构建：独占锁文件（等价 flock），等待上限 40 分钟 ----------
# 锁文件常驻不删除（删除会引入竞争窗口）；进程退出或崩溃时由系统关闭句柄自动释放。
# 获取构建锁：独占打开锁文件，被占用时轮询等待并打印提示，超时抛错。
function Get-BuildLock {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][int]$WaitMinutes
    )

    $buildLock = $null
    $stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
    $announced = $false
    $nextNoticeAt = 60.0

    while ($null -eq $buildLock) {
        try {
            $buildLock = [System.IO.File]::Open($Path, [System.IO.FileMode]::OpenOrCreate, [System.IO.FileAccess]::ReadWrite, [System.IO.FileShare]::None)
        }
        catch [System.IO.IOException] {
            $elapsed = $stopwatch.Elapsed.TotalSeconds
            if (-not $announced) {
                Write-Host "[等待] 另一个 Gradle 构建正在运行，排队中（锁：$Path，最长 $WaitMinutes 分钟）…" -ForegroundColor Yellow
                $announced = $true
            }
            elseif ($elapsed -ge $nextNoticeAt) {
                Write-Host ('[等待] 已等待 {0:N1} 分钟，仍在排队…' -f ($elapsed / 60)) -ForegroundColor Yellow
                $nextNoticeAt = $elapsed + 60
            }
            if ($elapsed -ge ($WaitMinutes * 60)) {
                throw "等待构建锁超时（$WaitMinutes 分钟）：$Path 仍被占用；请确认没有卡住的 Gradle 进程后重试。"
            }
            Start-Sleep -Milliseconds 1000
        }
    }

    return $buildLock
}

$lockPath = if ($env:COC_GRADLE_LOCK) { $env:COC_GRADLE_LOCK } else { Join-Path ([System.IO.Path]::GetTempPath()) 'coc-tool-next-gradle.lock' }
$lockDir = [System.IO.Path]::GetDirectoryName($lockPath)
if ($lockDir -and -not (Test-Path -LiteralPath $lockDir -PathType Container)) {
    New-Item -ItemType Directory -Path $lockDir -Force | Out-Null
}

try {
    $buildLock = Get-BuildLock -Path $lockPath -WaitMinutes 40
}
catch {
    Write-Host "错误：$($_.Exception.Message)" -ForegroundColor Red
    exit 1
}

# ---------- 4) 跑构建：参数与退出码原样透传，finally 释放锁 ----------
$exitCode = 1
try {
    & $gradlewBat @args
    $exitCode = $LASTEXITCODE
}
catch {
    Write-Host "错误：调用 gradlew.bat 失败：$($_.Exception.Message)" -ForegroundColor Red
    $exitCode = 1
}
finally {
    $buildLock.Dispose()
}

exit $exitCode
