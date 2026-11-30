"""
用 Deepseek 生成用户端响应式桌面布局 CSS。
PC 端（>=768px）：居中容器 + 侧边筛选栏 + 双列商家列表。
"""
import os
import httpx

KEY = os.environ.get("DEEPSEEK_API_KEY", "")

PROMPT = """为外卖用户端H5（Vue3+Vant4）生成响应式桌面端全局CSS。

需求：
- 手机端（<768px）：现有布局不变
- 平板/桌面（>=768px）：
  1. 页面最大宽度 1200px，居中显示，两侧留空白
  2. #app 或 .home 等主容器增加 max-width + margin:auto
  3. 商家列表（.m-list）变成两列 grid（gap: 16px）
  4. 推荐区（.rec-scroll）横向滚动变成三列 wrap（flex-wrap: wrap，每项 width: calc(33.33% - 8px)）
  5. hero 顶部：增大 padding，search 框最大宽度 600px 居中
  6. 分类导航（.cats）：超过12个分类时显示所有（取消横向溢出滚动）
  7. 商家卡片（.m-card）：hover 时 box-shadow 加深，cursor: pointer

只输出纯CSS，以 @media (min-width: 768px) { 开头，不要说明文字。"""

r = httpx.post("https://api.deepseek.com/chat/completions",
    headers={"Authorization": f"Bearer {KEY}"},
    json={"model": "deepseek-chat",
          "messages": [{"role": "user", "content": PROMPT}],
          "temperature": 0.2, "max_tokens": 2000},
    timeout=60)
r.raise_for_status()
content = r.json()["choices"][0]["message"]["content"]

with open(r"E:\BiSHe\waimai\tools\user_responsive.css", "w", encoding="utf-8") as f:
    f.write(content)

print(f"完成，{len(content)} 字符")
print(content[:300])
