@echo off
chcp 65001 >nul
echo ====================================================
echo   苏农课表 - 一键发布新版本并启动手机同步更新服务
echo ====================================================
echo.
set /p VER=请输入新版本号（直接回车保持当前版本，例如 1.0.3）: 
set /p NOTE=请输入更新说明（直接回车使用默认说明）: 

if "%VER%"=="" (
    powershell -ExecutionPolicy Bypass -File "%~dp0publish-update.ps1"
) else if "%NOTE%"=="" (
    powershell -ExecutionPolicy Bypass -File "%~dp0publish-update.ps1" -VersionName "%VER%"
) else (
    powershell -ExecutionPolicy Bypass -File "%~dp0publish-update.ps1" -VersionName "%VER%" -Notes "%NOTE%"
)
pause
