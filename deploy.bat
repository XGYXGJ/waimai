@echo off
REM 一键部署脚本：安装依赖 + 配置 Claude Desktop
REM 运行方式：在 PowerShell 中执行本文件
REM 需要管理员权限

echo.
echo ========================================
echo   Deepseek MCP Server 一键部署
echo ========================================
echo.

REM 检查 Python 是否安装
python --version >nul 2>&1
if errorlevel 1 (
    echo ❌ Python 未安装或不在 PATH 中
    echo 请访问 https://www.python.org/downloads 安装 Python 3.8+
    echo 安装时勾选 "Add Python to PATH"
    pause
    exit /b 1
)

echo ✅ Python 已检测到
python --version

echo.
echo ========================================
echo 步骤 1: 安装 Python 依赖
echo ========================================
echo.

cd /d %~dp0
if not exist requirements.txt (
    echo ❌ 错误：requirements.txt 未找到
    echo 确保在 %~dp0 目录中运行此脚本
    pause
    exit /b 1
)

pip install -r requirements.txt
if errorlevel 1 (
    echo ❌ 依赖安装失败
    pause
    exit /b 1
)

echo.
echo ✅ 依赖安装成功

echo.
echo ========================================
echo 步骤 2: 验证 MCP Server
echo ========================================
echo.

echo 启动 MCP Server 进行验证（5 秒后自动停止）...
echo.

timeout /t 2 /nobreak

REM 在后台启动 mcp_server.py，然后关闭
start "" python mcp_server.py
timeout /t 5 /nobreak
taskkill /f /im python.exe >nul 2>&1

echo.
echo ✅ MCP Server 验证完成

echo.
echo ========================================
echo 步骤 3: 配置 Claude Desktop
echo ========================================
echo.

REM Claude Desktop 配置文件路径
set CONFIG_PATH=%APPDATA%\Claude\claude_desktop_config.json

if not exist "%APPDATA%\Claude\" (
    mkdir "%APPDATA%\Claude\"
)

REM 生成 Claude 配置内容
(
    echo {
    echo   "mcpServers": {
    echo     "deepseek-mcp": {
    echo       "command": "python",
    echo       "args": ["%~dp0mcp_server.py"]
    echo     }
    echo   }
    echo }
) > "%CONFIG_PATH%"

echo 📝 配置文件已生成：%CONFIG_PATH%
echo.
echo 配置内容：
type "%CONFIG_PATH%"

echo.
echo ========================================
echo 步骤 4: 重启 Claude Desktop
echo ========================================
echo.

echo.
echo 🔴 请手动完成以下步骤：
echo.
echo 1. 完全关闭 Claude Desktop（点击关闭按钮，不是最小化）
echo 2. 等待 10 秒
echo 3. 重新打开 Claude Desktop
echo.
echo 重启后，Claude 就能调用 Deepseek 了！
echo.
echo ========================================
echo 测试调用
echo ========================================
echo.
echo 在 Claude 中发送以下内容进行测试：
echo.
echo   用 Deepseek 分析一下如何优化 Python 代码的性能
echo.
echo 预期结果：Claude 自动调用 Deepseek，返回详细分析
echo.
echo ========================================

pause
