import os
import httpx, json

KEY = os.environ.get("DEEPSEEK_API_KEY", "")

r = httpx.post("https://api.deepseek.com/chat/completions",
    headers={"Authorization": f"Bearer {KEY}"},
    json={"model": "deepseek-flash",
          "messages": [{"role": "user", "content": "Write CSS for a green button. Only output CSS."}],
          "temperature": 0.2, "max_tokens": 200},
    timeout=30)
data = r.json()
content = data["choices"][0]["message"]["content"]

with open(r"E:\BiSHe\waimai\tools\debug_out.txt", "w", encoding="utf-8") as f:
    f.write(f"status: {r.status_code}\n")
    f.write(f"content_len: {len(content)}\n")
    f.write(f"content: {repr(content[:200])}\n")
    f.write(f"finish_reason: {data['choices'][0]['finish_reason']}\n")
    f.write(f"usage: {json.dumps(data.get('usage',{}))}\n")

print("done")
