<#
.SYNOPSIS
    苏农课表 一键构建并发布新版本脚本 (支持手机同 Wi-Fi 秒级同步更新 + 云端 update.json 生成)
.EXAMPLE
    # 1. 直接发布当前版本并开启局域网更新服务：
    .\publish-update.ps1

    # 2. 自动升级版本号并填写更新日志，编译后发布：
    .\publish-update.ps1 -VersionName "1.0.3" -Notes "1. 优化课表视觉体验`n2. 修复教务导入细节"

    # 3. 仅构建并生成 release/ 目录（便于上传 GitHub/Gitee/OSS），不启动本地服务器：
    .\publish-update.ps1 -NoServe
#>
param(
    [string]$VersionName = "",
    [int]$VersionCode = 0,
    [string]$Notes = "1. 优化界面交互与稳定性`n2. 同步最新改进内容",
    [switch]$ForceUpdate,
    [switch]$SkipBuild,
    [switch]$NoServe,
    [int]$Port = 8765
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$AppGradle = Join-Path $ProjectRoot "app\build.gradle.kts"
$ReleaseDir = Join-Path $ProjectRoot "release"
$GradleBat = "C:\Users\yk\.gradle\tools\gradle-8.4\bin\gradle.bat"

$env:JAVA_HOME = "C:\Users\yk\jdk-17"
$env:ANDROID_HOME = "C:\Users\yk\android-sdk"

# 1. Read current versionCode & versionName from app/build.gradle.kts
$gradleContent = Get-Content $AppGradle -Raw -Encoding UTF8
$curCode = [int]([regex]::Match($gradleContent, 'versionCode\s*=\s*(\d+)').Groups[1].Value)
$curName = [regex]::Match($gradleContent, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value

# If user passed a new VersionName or VersionCode, update build.gradle.kts cleanly
if ($VersionName -ne "" -or $VersionCode -gt 0) {
    $newCode = if ($VersionCode -gt 0) { $VersionCode } else { $curCode + 1 }
    $newName = if ($VersionName -ne "") { $VersionName } else { $curName }
    $gradleContent = [regex]::Replace($gradleContent, 'versionCode\s*=\s*\d+', "versionCode = $newCode")
    $gradleContent = [regex]::Replace($gradleContent, 'versionName\s*=\s*"[^"]+"', "versionName = `"$newName`"")
    [System.IO.File]::WriteAllText($AppGradle, $gradleContent, (New-Object System.Text.UTF8Encoding $false))
    $curCode = $newCode
    $curName = $newName
    Write-Host "[版本已更新] versionName = $curName, versionCode = $curCode" -ForegroundColor Green
} else {
    Write-Host "[当前版本] versionName = $curName, versionCode = $curCode" -ForegroundColor Cyan
}

# 2. Build APK unless -SkipBuild
if (-not $SkipBuild) {
    Write-Host "[1/3] 正在编译打包 R8 瘦身版 APK..." -ForegroundColor Cyan
    Push-Location $ProjectRoot
    try {
        & $GradleBat assembleRelease
        if ($LASTEXITCODE -ne 0) { throw "Gradle 编译失败，请检查代码错误。" }
    } finally {
        Pop-Location
    }
}

$BuiltApk = Join-Path $ProjectRoot "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $BuiltApk)) {
    throw "未找到编译后的 APK：$BuiltApk"
}

# 3. Copy APK & generate update.json in release/
New-Item -ItemType Directory -Force -Path $ReleaseDir | Out-Null
$AsciiApkName = "szai-schedule-v$curName.apk"
$ReleaseApkPath = Join-Path $ReleaseDir $AsciiApkName
$FriendlyRootApk = Join-Path $ProjectRoot "苏农课表-v$curName.apk"

Copy-Item -Force $BuiltApk $ReleaseApkPath
Copy-Item -Force $BuiltApk $FriendlyRootApk

$ApkInfo = Get-Item $ReleaseApkPath
$Sha256 = (Get-FileHash -Path $ReleaseApkPath -Algorithm SHA256).Hash.ToLower()
$Today = (Get-Date).ToString("yyyy-MM-dd")

$UpdateObj = [ordered]@{
    versionCode   = $curCode
    versionName   = $curName
    title         = "发现新版本 v$curName"
    releaseNotes  = $Notes
    apkUrl        = $AsciiApkName
    sha256        = $Sha256
    fileSizeBytes = $ApkInfo.Length
    publishedAt   = $Today
    forceUpdate   = [bool]$ForceUpdate
}

$UpdateJsonPath = Join-Path $ReleaseDir "update.json"
$JsonText = $UpdateObj | ConvertTo-Json -Depth 4
[System.IO.File]::WriteAllText($UpdateJsonPath, $JsonText, (New-Object System.Text.UTF8Encoding $false))

Write-Host "[2/3] 已生成发布文件：" -ForegroundColor Green
Write-Host "  - 更新清单: $UpdateJsonPath"
Write-Host "  - 发布 APK: $ReleaseApkPath ($([math]::Round($ApkInfo.Length / 1MB, 2)) MB)"
Write-Host "  - SHA-256 : $Sha256"

# Detect LAN IP
$LanIp = (Get-NetIPAddress -AddressFamily IPv4 |
    Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' -and $_.IPAddress -notlike '198.18.*' -and $_.InterfaceAlias -notlike '*vEthernet*' } |
    Select-Object -First 1 -ExpandProperty IPAddress)
if (-not $LanIp) { $LanIp = "127.0.0.1" }

Write-Host ""
Write-Host "============================================================" -ForegroundColor Yellow
Write-Host "  手机端「设置 -> 软件更新 -> 更新源地址」填写：" -ForegroundColor Yellow
Write-Host "  http://${LanIp}:${Port}/update.json" -ForegroundColor White
Write-Host "  (若部署到云端，只需将 release\ 目录上传至 GitHub/Gitee Pages 或 OSS)" -ForegroundColor Gray
Write-Host "============================================================" -ForegroundColor Yellow

if (-not $NoServe) {
    Write-Host "[3/3] 正在启动局域网热更新服务器（端口 $Port），按 Ctrl+C 停止..." -ForegroundColor Cyan
    python -m http.server $Port --bind 0.0.0.0 --directory $ReleaseDir
}
