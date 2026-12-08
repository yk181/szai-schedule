<#
.SYNOPSIS
    苏农课表 一键编译并发布新版本到 GitHub Releases（手机任意网络自动检测并一键升级）
.EXAMPLE
    .\publish-github.ps1 -VersionName "1.0.4" -Notes "1. 优化课表显示效果`n2. 修复已知问题"
#>
param(
    [string]$VersionName = "",
    [int]$VersionCode = 0,
    [string]$Notes = "1. 优化课表体验与教务导入稳定性`n2. 同步最新改进",
    [string]$Repo = "yk181/szai-schedule",
    [switch]$ForceUpdate,
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$AppGradle = Join-Path $ProjectRoot "app\build.gradle.kts"
$ReleaseDir = Join-Path $ProjectRoot "release"
$GradleBat = "C:\Users\yk\.gradle\tools\gradle-8.4\bin\gradle.bat"

$env:JAVA_HOME = "C:\Users\yk\jdk-17"
$env:ANDROID_HOME = "C:\Users\yk\android-sdk"

# Verify GitHub CLI login first
gh auth status 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) {
    throw "尚未登录 GitHub CLI。请先运行 `gh auth login --web -h github.com -p https` 完成一次授权。"
}

# 1. Read & optionally bump version in app/build.gradle.kts
$gradleContent = [System.IO.File]::ReadAllText($AppGradle, [System.Text.Encoding]::UTF8)
$curCode = [int]([regex]::Match($gradleContent, 'versionCode\s*=\s*(\d+)').Groups[1].Value)
$curName = [regex]::Match($gradleContent, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value

if ($VersionName -ne "" -or $VersionCode -gt 0) {
    $newCode = if ($VersionCode -gt 0) { $VersionCode } else { $curCode + 1 }
    $newName = if ($VersionName -ne "") { $VersionName } else { $curName }
    $gradleContent = [regex]::Replace($gradleContent, 'versionCode\s*=\s*\d+', "versionCode = $newCode")
    $gradleContent = [regex]::Replace($gradleContent, 'versionName\s*=\s*"[^"]+"', "versionName = `"$newName`"")
    [System.IO.File]::WriteAllText($AppGradle, $gradleContent, (New-Object System.Text.UTF8Encoding $false))
    $curCode = $newCode
    $curName = $newName
    Write-Host "[版本已更新] v$curName (Build $curCode)" -ForegroundColor Green
} else {
    Write-Host "[发布版本] v$curName (Build $curCode)" -ForegroundColor Cyan
}

# 2. Build & test APK
Push-Location $ProjectRoot
try {
    if (-not $SkipBuild) {
        Write-Host "[1/4] 正在运行单元测试并编译 R8 瘦身版 Release APK..." -ForegroundColor Cyan
        & $GradleBat testDebugUnitTest assembleRelease
        if ($LASTEXITCODE -ne 0) { throw "Gradle 测试或编译失败。" }
    }

    $BuiltApk = Join-Path $ProjectRoot "app\build\outputs\apk\release\app-release.apk"
    if (-not (Test-Path $BuiltApk)) { throw "未找到 APK：$BuiltApk" }

    # 3. Prepare release/update.json & APK
    New-Item -ItemType Directory -Force -Path $ReleaseDir | Out-Null
    $Tag = "v$curName"
    $AsciiApkName = "szai-schedule-v$curName.apk"
    $ReleaseApkPath = Join-Path $ReleaseDir $AsciiApkName
    $FriendlyRootApk = Join-Path $ProjectRoot "苏农课表-v$curName.apk"

    Copy-Item -Force $BuiltApk $ReleaseApkPath
    Copy-Item -Force $BuiltApk $FriendlyRootApk

    $ApkInfo = Get-Item $ReleaseApkPath
    $Sha256 = (Get-FileHash -Path $ReleaseApkPath -Algorithm SHA256).Hash.ToLower()
    $Today = (Get-Date).ToString("yyyy-MM-dd")
    $CanonicalApkUrl = "https://github.com/$Repo/releases/download/$Tag/$AsciiApkName"

    $UpdateObj = [ordered]@{
        versionCode   = $curCode
        versionName   = $curName
        title         = "发现新版本 v$curName"
        releaseNotes  = $Notes
        apkUrl        = $CanonicalApkUrl
        sha256        = $Sha256
        fileSizeBytes = $ApkInfo.Length
        publishedAt   = $Today
        forceUpdate   = [bool]$ForceUpdate
    }

    $UpdateJsonPath = Join-Path $ReleaseDir "update.json"
    $JsonText = $UpdateObj | ConvertTo-Json -Depth 4
    [System.IO.File]::WriteAllText($UpdateJsonPath, $JsonText, (New-Object System.Text.UTF8Encoding $false))

    Write-Host "[2/4] 正在提交并推送代码与 update.json 到 GitHub..." -ForegroundColor Cyan
    git add -A
    $status = git status --porcelain
    if ($status) {
        git commit -m "release: $Tag"
    }
    git push origin main

    Write-Host "[3/4] 正在发布 GitHub Release $Tag 并上传 APK 与更新清单..." -ForegroundColor Cyan
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    gh release view $Tag --repo $Repo *> $null
    $releaseExists = ($LASTEXITCODE -eq 0)
    $ErrorActionPreference = $prevPref

    if ($releaseExists) {
        gh release upload $Tag $ReleaseApkPath $UpdateJsonPath --repo $Repo --clobber
        gh release edit $Tag --repo $Repo --title "苏农课表 $Tag" --notes $Notes
    } else {
        gh release create $Tag $ReleaseApkPath $UpdateJsonPath --repo $Repo --title "苏农课表 $Tag" --notes $Notes
    }
    if ($LASTEXITCODE -ne 0) { throw "GitHub Release 发布失败。" }

    Write-Host ""
    Write-Host "============================================================" -ForegroundColor Green
    Write-Host "  [4/4] 发布成功！手机在任意网络（4G/5G/校园网）打开 App 即可检测到 $Tag 更新！" -ForegroundColor Green
    Write-Host "  Release 页面: https://github.com/$Repo/releases/tag/$Tag" -ForegroundColor White
    Write-Host "  SHA-256    : $Sha256" -ForegroundColor Gray
    Write-Host "============================================================" -ForegroundColor Green
} finally {
    Pop-Location
}
