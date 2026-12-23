@echo off
chcp 65001 >nul
setlocal EnableExtensions
cd /d "%~dp0"

if not exist "neo4j.dump" (
    echo [错误] 当前目录缺少 neo4j.dump。
    echo 请先向项目负责人取得私有 Neo4j 备份，并放到本脚本同目录。
    pause
    exit /b 1
)

set "NEO4J_HOME=%~1"
if not defined NEO4J_HOME set /p "NEO4J_HOME=请输入 Neo4j 安装根目录："
set "NEO4J_ADMIN=%NEO4J_HOME%\bin\neo4j-admin.bat"

if not exist "%NEO4J_ADMIN%" (
    echo [错误] 找不到 %NEO4J_ADMIN%
    echo 用法：%~nx0 "E:\neo4j\neo4j-community-5.26.9\neo4j-community-5.26.9"
    pause
    exit /b 1
)

netstat -ano | findstr ":7687 " | findstr "LISTENING" >nul
if not errorlevel 1 (
    echo [错误] 检测到 Neo4j 仍在运行。请先完全停止 Neo4j，再重新执行本脚本。
    pause
    exit /b 1
)

echo.
echo 将把 neo4j.dump 导入为 Neo4j 的 neo4j 数据库。
echo 警告：同名数据库会被覆盖，已有数据请先自行备份。
set /p "CONFIRM=确认继续请输入 YES："
if /i not "%CONFIRM%"=="YES" (
    echo 已取消，未修改数据库。
    pause
    exit /b 0
)

"%NEO4J_ADMIN%" database load neo4j "--from-path=%~dp0" --overwrite-destination=true
if errorlevel 1 (
    echo [失败] Neo4j 导入未完成，请确认数据库已停止，并使用兼容的 Neo4j 5.26 版本。
    pause
    exit /b 1
)

echo.
echo [完成] Neo4j 图谱导入成功，现在可以重新启动 Neo4j。
pause
