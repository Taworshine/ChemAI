@echo off
chcp 65001 >nul
setlocal EnableExtensions
cd /d "%~dp0"

if not exist "mind_empower_backup.sql" (
    echo [错误] 当前目录缺少 mind_empower_backup.sql。
    echo 请先向项目负责人取得私有 MySQL 备份，并放到本脚本同目录。
    pause
    exit /b 1
)

if "%~1"=="" (
    set "MYSQL_EXE=mysql"
) else (
    set "MYSQL_EXE=%~1"
)

"%MYSQL_EXE%" --version >nul 2>&1
if errorlevel 1 (
    echo [错误] 找不到 MySQL 命令行工具。
    echo 可将 mysql.exe 完整路径作为第一个参数传入，例如：
    echo %~nx0 "D:\mysql\bin\mysql.exe"
    pause
    exit /b 1
)

echo.
echo 将把 mind_empower_backup.sql 导入本机 MySQL。
echo 同名数据表可能被覆盖，已有数据请先自行备份。
set /p "CONFIRM=确认继续请输入 YES："
if /i not "%CONFIRM%"=="YES" (
    echo 已取消，未修改数据库。
    pause
    exit /b 0
)

set "MYSQL_USER=root"
set /p "MYSQL_USER=MySQL 用户名 [root]："
if "%MYSQL_USER%"=="" set "MYSQL_USER=root"

echo 正在导入，接下来请在命令行中输入 MySQL 密码。
echo 密码输入时不会显示字符，这是正常现象。
"%MYSQL_EXE%" -u "%MYSQL_USER%" -p --default-character-set=utf8mb4 < "mind_empower_backup.sql"
if errorlevel 1 (
    echo [失败] MySQL 导入未完成，请检查用户名、密码和 MySQL 服务。
    pause
    exit /b 1
)

echo.
echo [完成] mind_empower 数据库导入成功。
pause
