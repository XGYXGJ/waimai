import sys, httpx

KEY = os.environ.get("DEEPSEEK_API_KEY", "")
PROMPT = """为外卖骑手APP（Vue3+Vant4）抢单大厅页面重新设计完整CSS样式。

设计规范：
- 主色：#07c160（深绿），辅色：#06ad56（深一度）
- 背景：#f0f4f0（浅绿灰）
- 卡片：白色背景，box-shadow: 0 2px 12px rgba(0,0,0,0.08)，border-radius: 12px
- margin: 10px 12px，padding: 16px
- 顶部 nav-bar：通过 :deep(.van-nav-bar) 设置背景色 #07c160，标题、图标白色

卡片布局：
- .card-head：左侧「🏪商家名」（font-size:15px bold），右侧订单号（12px灰色）
- .card-addr：地址行+联系人行，左侧图标对齐（color:#07c160），font-size:13px
- .fee-row：flex三格，「配送费/里程/到手」，到手金额绿色加粗突出（#07c160，font-size:16px bold）
- .card-foot：底部单独「抢单」按钮，全宽、高48px、绿色渐变(#07c160→#06ad56)、白色bold文字
- 卡片:active时 transform:scale(0.99)，box-shadow轻微加强

位置状态条：
- .loc-bar（有定位）：高6px纯色绿条(#07c160)，不显示文字
- .loc-bar.warn（无定位）：高36px橙色背景(#fff7e6)，橙色文字(#fa8c16)，左侧警告图标

整体样式：
- 背景 #f0f4f0
- 底部 tabbar 留空：padding-bottom: calc(60px + env(safe-area-inset-bottom))
- pull-refresh 区域 min-height 适当

只输出 <style scoped> 标签内的完整CSS代码，使用 CSS 变量，不要任何说明文字。"""

r = httpx.post("https://api.deepseek.com/chat/completions",
    headers={"Authorization": f"Bearer {KEY}"},
    json={"model": "deepseek-flash", "messages": [{"role": "user", "content": PROMPT}],
          "temperature": 0.2, "max_tokens": 2500},
    timeout=60)
r.raise_for_status()
content = r.json()["choices"][0]["message"]["content"]

# 写入文件（UTF-8）
with open(r"E:\BiSHe\waimai\tools\hall_new_style.css", "w", encoding="utf-8") as f:
    f.write(content)

print(f"生成完成，共 {len(content)} 字符")

KEY = os.environ.get("DEEPSEEK_API_KEY", "")
PROMPT = """为外卖骑手APP（Vue3+Vant4）抢单大厅页面重新设计完整CSS样式。

设计规范：
- 主色：#07c160（深绿），辅色：#06ad56（深一度）
- 背景：#f0f4f0（浅绿灰）
- 卡片：白色背景，box-shadow: 0 2px 12px rgba(0,0,0,0.08)，border-radius: 12px
- margin: 10px 12px，padding: 16px
- 顶部 nav-bar：通过 :deep(.van-nav-bar) 设置背景色 #07c160，标题、图标白色

卡片布局：
- .card-head：左侧「🏪商家名」（font-size:15px bold），右侧订单号（12px灰色）
- .card-addr：地址行+联系人行，左侧图标对齐（color:#07c160），font-size:13px
- .fee-row：flex三格，「配送费/里程/到手」，到手金额绿色加粗突出（#07c160，font-size:16px bold）
- .card-foot：底部单独「抢单」按钮，全宽、高48px、绿色渐变(#07c160→#06ad56)、白色bold文字
- 卡片:active时 transform:scale(0.99)，box-shadow轻微加强

位置状态条：
- .loc-bar（有定位）：高6px纯色绿条(#07c160)，不显示文字
- .loc-bar.warn（无定位）：高36px橙色背景(#fff7e6)，橙色文字(#fa8c16)，左侧警告图标

整体样式：
- 背景 #f0f4f0
- 底部 tabbar 留空：padding-bottom: calc(60px + env(safe-area-inset-bottom))
- pull-refresh 区域 min-height 适当

只输出 <style scoped> 标签内的完整CSS代码，使用 CSS 变量，不要任何说明文字。"""

r = httpx.post("https://api.deepseek.com/chat/completions",
    headers={"Authorization": f"Bearer {KEY}"},
    json={"model": "deepseek-flash", "messages": [{"role": "user", "content": PROMPT}],
          "temperature": 0.2, "max_tokens": 2500},
    timeout=60)
r.raise_for_status()
print(r.json()["choices"][0]["message"]["content"])
