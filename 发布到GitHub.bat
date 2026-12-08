@echo off
chcp 65001 >nul
echo ====================================================
echo   苏农课表 - 一键编译并发布新版本到 GitHub 云端
echo   发布完成后手机在任意网络均可自动检测更新！
echo ====================================================
echo.
set /p VER=请输入新版本号（例如 1.0.4，直接回车发布当前版本）: 
set /p NOTE=请输入更新说明（直接回车使用默认说明）: 

if "%VER%"=="" (
    powershell -ExecutionPolicy Bypass -File "%~dp0publish-github.ps1"
) else if "%NOTE%"=="" (
    powershell -ExecutionPolicy Bypass -File "%~dp0publish-github.ps1" -VersionName "%VER%"
) else (
    powershell -ExecutionPolicy Bypass -File "%~dp0publish-github.ps1" -VersionName "%VER%" -Notes "%NOTE%"
)
pause
