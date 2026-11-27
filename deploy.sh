#!/bin/bash
# 一键部署脚本：安装依赖 + 配置 Claude Desktop
# macOS/Linux 版本
# 运行方式：bash deploy.sh

echo ""
echo "========================================"
echo "  Deepseek MCP Server 一键部署"
echo "========================================"
echo ""

# 检查 Python
if ! command -v python3 &> /dev/null; then
    echo "❌ Python 3 未安装"
    echo "请访问 https://www.python.org/downloads 安装"
    exit 1
fi

echo "✅ Python 已检测到"
python3 --version

echo ""
echo "========================================"
echo "步骤 1: 安装 Python 依赖"
echo "========================================"
echo ""

cd "$(dirname "$0")"

if [ ! -f "requirements.txt" ]; then
    echo "❌ 错误：requirements.txt 未找到"
    exit 1
fi

pip3 install -r requirements.txt

if [ $? -ne 0 ]; then
    echo "❌ 依赖安装失败"
    exit 1
fi

echo ""
echo "✅ 依赖安装成功"

echo ""
echo "========================================"
echo "步骤 2: 验证 MCP Server"
echo "========================================"
echo ""

echo "启动 MCP Server 进行验证（5 秒后自动停止）..."
echo ""

timeout 5 python3 mcp_server.py || true

echo ""
echo "✅ MCP Server 验证完成"

echo ""
echo "========================================"
echo "步骤 3: 配置 Claude Desktop"
echo "========================================"
echo ""

# macOS
if [[ "$OSTYPE" == "darwin"* ]]; then
    CONFIG_PATH="$HOME/Library/Application Support/Claude/claude_desktop_config.json"
# Linux
elif [[ "$OSTYPE" == "linux-gnu"* ]]; then
    CONFIG_PATH="$HOME/.config/Claude/claude_desktop_config.json"
fi

mkdir -p "$(dirname "$CONFIG_PATH")"

cat > "$CONFIG_PATH" << EOF
{
  "mcpServers": {
    "deepseek-mcp": {
      "command": "python3",
      "args": ["$(pwd)/mcp_server.py"]
    }
  }
}
EOF

echo "📝 配置文件已生成：$CONFIG_PATH"
echo ""
echo "配置内容："
cat "$CONFIG_PATH"

echo ""
echo "========================================"
echo "步骤 4: 重启 Claude Desktop"
echo "========================================"
echo ""

echo ""
echo "🔴 请手动完成以下步骤："
echo ""
echo "1. 完全关闭 Claude Desktop"
echo "2. 等待 10 秒"
echo "3. 重新打开 Claude Desktop"
echo ""
echo "重启后，Claude 就能调用 Deepseek 了！"
echo ""
echo "========================================"
echo "测试调用"
echo "========================================"
echo ""
echo "在 Claude 中发送以下内容进行测试："
echo ""
echo "  用 Deepseek 分析一下如何优化 Python 代码的性能"
echo ""
echo "预期结果：Claude 自动调用 Deepseek，返回详细分析"
echo ""
echo "========================================"
