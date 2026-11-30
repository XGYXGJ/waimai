"""
用 Deepseek chat 生成骑手端和用户端 UI 优化代码。
使用 deepseek-chat（非推理模型），避免 reasoning token 耗尽问题。
"""
import os
import httpx, json

KEY = os.environ.get("DEEPSEEK_API_KEY", "")

def call(prompt: str, max_tokens: int = 4000) -> str:
    r = httpx.post("https://api.deepseek.com/chat/completions",
        headers={"Authorization": f"Bearer {KEY}"},
        json={"model": "deepseek-chat",   # 使用非推理版本
              "messages": [{"role": "user", "content": prompt}],
              "temperature": 0.2, "max_tokens": max_tokens},
        timeout=90)
    r.raise_for_status()
    data = r.json()
    return data["choices"][0]["message"]["content"]


HALL_CSS_PROMPT = """为外卖骑手APP（Vue3+Vant4）抢单大厅页面重新设计完整CSS样式。

设计规范：
- 主色：#07c160（深绿），辅色：#06ad56（深一度）
- 背景：#f0f4f0（浅绿灰），卡片白色+box-shadow，border-radius:12px
- 顶部 nav-bar：:deep(.van-nav-bar)背景#07c160，标题白色

卡片结构（class名称必须保持）：
- .hall：整体容器，背景#f0f4f0，底部留白
- .loc-bar：有定位时高6px纯绿色条（无文字）
- .loc-bar.warn：无定位时高36px橙色警告条，显示文字
- .order-card：白色卡片，margin:10px 12px，padding:16px，圆角12px，强阴影
- .card-head：flex，左侧商家名（15px bold），右侧订单号（12px灰色）
- .shop：flex对齐，包含.shop-name和van-tag
- .card-addr：地址/联系人行，图标绿色，13px字体
- .fee-row：flex三格均分，每格.fee包含.fee-label(11px灰色)+.fee-value(14px bold)
- .income .fee-value：绿色加粗突出，16px
- .card-foot：flex两端对齐，左侧.time（12px灰色），右侧抢单按钮（由Vant渲染，不需要额外样式）
- .load-failed：居中错误提示

:active态：卡片 transform:scale(0.99)，box-shadow加强

只输出<style scoped>标签内的完整CSS，不要代码块标记和说明文字，直接以 .hall { 开头。"""

DELIVERING_CSS_PROMPT = """为外卖骑手APP（Vue3+Vant4）「进行中订单」页面重新设计CSS。

设计规范同抢单大厅：主色#07c160，背景#f0f4f0，卡片白色圆角12px阴影。

class名称（必须保持）：
- .delivering：整体容器
- .order-card：订单卡片
- .card-head：商家名+订单号
- .shop-name, .order-no：同大厅
- .card-addr, .addr-line, .ico, .addr-text：地址行
- .fee-row, .fee, .fee-label, .fee-value, .income：费用展示
- .card-foot：底部操作区，flex右对齐，gap:8px
- .ops：按钮组，flex gap:8px
- .load-failed：加载失败提示

状态标签 van-tag[type=warning]：通过:deep()调整为圆角胶囊样式

只输出CSS，直接以 .delivering { 开头，不要代码块标记。"""


print("生成抢单大厅CSS...")
hall_css = call(HALL_CSS_PROMPT)

print("生成进行中订单CSS...")
delivering_css = call(DELIVERING_CSS_PROMPT)

with open(r"E:\BiSHe\waimai\tools\hall_style.css", "w", encoding="utf-8") as f:
    f.write(hall_css)

with open(r"E:\BiSHe\waimai\tools\delivering_style.css", "w", encoding="utf-8") as f:
    f.write(delivering_css)

print(f"hall_css: {len(hall_css)} chars")
print(f"delivering_css: {len(delivering_css)} chars")
print("完成！")
