import os
import httpx, json, sys
sys.stdout.reconfigure(encoding='utf-8')

r = httpx.post(
    'https://api.deepseek.com/chat/completions',
    headers={'Authorization': 'Bearer ' + os.environ.get('DEEPSEEK_API_KEY', '')},
    json={
        'model': 'deepseek-flash',
        'messages': [{'role': 'user', 'content': '用三句话介绍外卖系统的核心模块'}],
        'temperature': 0.7,
        'max_tokens': 300,
        'stream': False
    },
    timeout=30
)
print('HTTP Status:', r.status_code)
d = r.json()
print('Deepseek 回复:')
print(d['choices'][0]['message']['content'])
print('\nToken 使用:', d.get('usage', {}).get('total_tokens', 0))
