"""
用 Deepseek 生成骑手端 Hall.vue 现代化 UI 优化代码。
参考美团骑手 APP 风格：绿色主题、卡片阴影、大按钮、状态进度条。
"""
import httpx, sys, json, os
from pathlib import Path


def _load_env(env_path: Path) -> None:
    """加载项目根目录 .env（不存在则跳过，依赖系统环境变量）"""
    if env_path.exists():
        for line in env_path.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, _, v = line.partition("=")
                os.environ.setdefault(k.strip(), v.strip().strip('"').strip("'"))


_load_env(Path(__file__).resolve().parents[1] / ".env")

DEEPSEEK_API_KEY = os.environ.get("DEEPSEEK_API_KEY", "")
DEEPSEEK_BASE_URL = os.environ.get("DEEPSEEK_BASE_URL", "https://api.deepseek.com")

CURRENT_HALL_CSS = """
/* 现有 Hall.vue 的 CSS（需要升级） */
.hall { min-height: 100vh; padding-bottom: calc(60px + env(safe-area-inset-bottom)); background: #f5f5f5; }
.loc-bar { display: flex; align-items: center; gap: 6px; padding: 8px 14px; font-size: 12px; color: #1989fa; background: #ecf9ff; }
.loc-bar.warn { color: #ee0a24; background: #ffeced; }
.order-card { background: #fff; margin: 10px 12px; border-radius: 10px; padding: 14px; }
.card-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.shop { display: flex; align-items: center; gap: 6px; min-width: 0; }
.shop-name { font-size: 15px; font-weight: 600; color: #222; }
.order-no { color: #999; font-size: 12px; }
.fee-row { display: flex; justify-content: space-between; padding: 10px 0; border-top: 1px solid #f5f5f5; }
.fee { display: flex; flex-direction: column; align-items: center; }
.fee-label { font-size: 11px; color: #999; }
.fee-value { font-size: 14px; font-weight: 600; color: #333; margin-top: 2px; }
.income .fee-value { color: #07c160; }
.card-foot { display: flex; justify-content: space-between; align-items: center; padding-top: 10px; border-top: 1px solid #f5f5f5; }
.time { font-size: 12px; color: #999; }
"""

PROMPT = f"""
你是一个资深移动端 UI 工程师，请为外卖骑手APP（Vue3 + Vant4）的抢单大厅页面（Hall.vue）重新设计 CSS 样式。

要求：
1. 视觉风格参考美团骑手 APP：深绿色主色(#07c160)、卡片白色背景+强阴影、圆角12px
2. 订单卡片分为三区：
   - 顶部：商家名（左）+ 订单号（右），商家名字加图标前缀🏪
   - 中部：收货地址行 + 联系人行，左侧图标对齐
   - 底部：三格数据（配送费/配送里程/预计到手），到手金额绿色加粗突出
3. 抢单按钮：全宽度、高48px、深绿色渐变(#07c160→#06ad56)、白色文字、font-size 16px bold
4. 位置状态条：有定位时绿色细条（高6px），无定位时橙色警告条（高36px，带文字说明）
5. 卡片hover/active：轻微下压 scale(0.99)，box-shadow 加深
6. 整体背景：#f0f4f0（浅绿灰色）
7. 顶部 nav-bar：深绿色背景，白色标题
8. 适配手机端（375px宽基准）

现有样式供参考：
{CURRENT_HALL_CSS}

请只输出 <style scoped> 标签内的完整 CSS 代码，不要其他解释。
格式：
<style scoped>
/* ... CSS 代码 ... */
</style>
"""

def call_deepseek(prompt: str) -> str:
    client = httpx.Client(timeout=60)
    response = client.post(
        f"{DEEPSEEK_BASE_URL}/chat/completions",
        headers={"Authorization": f"Bearer {DEEPSEEK_API_KEY}"},
        json={
            "model": "deepseek-flash",
            "messages": [{"role": "user", "content": prompt}],
            "temperature": 0.3,
            "max_tokens": 3000,
            "stream": False
        }
    )
    response.raise_for_status()
    return response.json()["choices"][0]["message"]["content"]


if __name__ == "__main__":
    print("正在调用 Deepseek 生成骑手端 Hall.vue 新样式...", file=sys.stderr)
    result = call_deepseek(PROMPT)
    print(result)
