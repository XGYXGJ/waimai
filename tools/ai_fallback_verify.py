#!/usr/bin/env python3
"""
AI 模型池三级降级、冷却熔断与业务零阻塞兜底实测脚本（零外部依赖，纯 Python 标准库）

验证链路：
1. 探活失败：向无效 API Key 发起 /api/admin/ai-models/test，记录 401 报错与耗时
2. 1→2 级自动熔断切换：临时置顶一个失效主模型，请求 /api/ai/chat，观察：
   - 第 1 次请求：主模型 401 失败 → 进入 60s 冷却 → 自动无缝切到备用健康模型返回（degraded=false）
   - 第 2 次请求：冷却期内直接跳过失效主模型，fails 不再增加且跳过重试开销
3. 3 级全池失效业务兜底：临时关闭其余健康模型，请求 /api/ai/chat 与 /api/recommend/daily?refresh=1，观察：
   - 连续失败触发线性退避冷却（60s -> 120s）
   - AI 客服与推荐接口均返回 HTTP 200（degraded=true）及内置兜底文案/规则推荐理由，不阻塞主流程
4. finally 自动删除临时测试模型并恢复原有模型池启停状态
"""

import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "http://localhost:8081"


def http_req(method: str, path: str, token: str = None, body=None, timeout: int = 45):
    url = BASE + path
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    t0 = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8")
            ms = round((time.perf_counter() - t0) * 1000, 2)
            return resp.status, json.loads(raw), ms
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", errors="replace")
        ms = round((time.perf_counter() - t0) * 1000, 2)
        try:
            parsed = json.loads(raw)
        except Exception:
            parsed = {"raw": raw}
        return e.code, parsed, ms


def login(phone: str, password: str) -> str:
    code, res, _ = http_req("POST", "/api/auth/login", body={"phone": phone, "password": password})
    if code != 200 or res.get("code") not in (0, 200):
        raise RuntimeError(f"登录失败 {phone}: HTTP {code} {res}")
    return res["data"]["accessToken"]


def main():
    print("========== AI 模型池三级降级与熔断实测 ==========")
    admin_tk = login("admin", "admin123")
    user_tk = login("13700002101", "123456")

    _, base_models_res, _ = http_req("GET", "/api/admin/ai-models", token=admin_tk)
    base_models = base_models_res.get("data", [])
    print(f"\n[0] 基线模型池（共 {len(base_models)} 个）:")
    for m in base_models:
        print(f"    id={m['id']} priority={m['priority']} enabled={m['enabled']} "
              f"provider={m['provider']} modelId={m['modelId']} name={m['name']}")

    # Stage 1: 单模型探活测试（不落库）
    print("\n[1] Stage 1 — 失效 Key 探活测试 (POST /api/admin/ai-models/test)")
    _, probe_res, probe_ms = http_req(
        "POST",
        "/api/admin/ai-models/test",
        token=admin_tk,
        body={
            "name": "[降级实测]失效主模型",
            "provider": "openai",
            "baseUrl": "https://api.deepseek.com",
            "apiKey": "sk-invalid-fallback-test-000",
            "modelId": "deepseek-chat-invalid-test",
            "timeout": 10,
        },
    )
    print(f"    HTTP耗时={probe_ms}ms | resp={json.dumps(probe_res.get('data'), ensure_ascii=False)}")

    temp_id = None
    disabled_ids = []

    try:
        # 创建临时失效主模型并置顶
        _, save_res, _ = http_req(
            "POST",
            "/api/admin/ai-models",
            token=admin_tk,
            body={
                "name": "[降级实测]失效主模型",
                "provider": "openai",
                "baseUrl": "https://api.deepseek.com",
                "apiKey": "sk-invalid-fallback-test-000",
                "modelId": "deepseek-chat-invalid-test",
                "enabled": 1,
                "timeout": 10,
                "remark": "自动化降级测试临时节点，执行完自动删除",
            },
        )
        temp_id = save_res["data"]["id"]
        http_req("POST", f"/api/admin/ai-models/{temp_id}/move?direction=top", token=admin_tk)
        print(f"\n[2] Stage 2 — 1→2 级自动熔断切换（已临时置顶失效模型 id={temp_id}）")

        # 第一次请求：触发主模型 401 -> 60s 冷却 -> 自动切备用模型成功
        code1, chat1, ms1 = http_req(
            "POST",
            "/api/ai/chat",
            token=user_tk,
            body={"content": "你好，用15字以内推荐一道下饭菜"},
            timeout=60,
        )
        d1 = chat1.get("data", {})
        print(f"    第1次对话 (触发熔断+切换): HTTP={code1}, elapsed={ms1}ms, "
              f"degraded={d1.get('degraded')}, reply={str(d1.get('reply', ''))[:80]!r}")

        _, st1_res, _ = http_req("GET", "/api/admin/ai-models/status", token=admin_tk)
        print(f"    熔断后模型池状态快照:\n    {json.dumps(st1_res.get('data'), ensure_ascii=False, indent=2)}")

        # 第二次请求：验证冷却期内不再优先撞击失效主模型
        code2, chat2, ms2 = http_req(
            "POST",
            "/api/ai/chat",
            token=user_tk,
            body={"content": "再来一句10字以内的开胃菜建议"},
            timeout=60,
        )
        d2 = chat2.get("data", {})
        print(f"\n    第2次对话 (冷却期跳过主模型): HTTP={code2}, elapsed={ms2}ms, "
              f"degraded={d2.get('degraded')}, reply={str(d2.get('reply', ''))[:80]!r}")

        _, st2_res, _ = http_req("GET", "/api/admin/ai-models/status", token=admin_tk)
        print(f"    第2次后模型池状态快照:\n    {json.dumps(st2_res.get('data'), ensure_ascii=False, indent=2)}")

        # Stage 3: 临时禁用其余健康模型，验证全池不可用时的 3 级业务兜底降级
        print("\n[3] Stage 3 — 全池失效 3 级业务兜底降级（临时禁用其余健康模型）")
        for m in base_models:
            if m.get("enabled") == 1 and m["id"] != temp_id:
                http_req("PUT", f"/api/admin/ai-models/{m['id']}/enabled?enabled=0", token=admin_tk)
                disabled_ids.append(m["id"])
        print(f"    已临时禁用原健康模型 IDs={disabled_ids}，当前仅剩失效模型 id={temp_id}")

        # 3a: 连续触发 2 次失败观察退避，并验证 AI 客服返回 HTTP 200 + 兜底话术
        code3, chat3, ms3 = http_req(
            "POST",
            "/api/ai/chat",
            token=user_tk,
            body={"content": "今天中午吃什么好？"},
            timeout=30,
        )
        d3 = chat3.get("data", {})
        print(f"    全池失效-AI客服: HTTP={code3}, elapsed={ms3}ms, "
              f"degraded={d3.get('degraded')}, reply={str(d3.get('reply', ''))[:100]!r}")

        # 3b: 验证每日推荐在全池失效时返回 HTTP 200 + 规则兜底理由（不阻塞下单）
        code4, rec4, ms4 = http_req(
            "GET",
            "/api/recommend/daily?lng=113.3195&lat=23.0975&refresh=1",
            token=user_tk,
            timeout=30,
        )
        r4 = rec4.get("data", {})
        items = r4.get("items") or []
        sample_reasons = [(it.get("dishName"), it.get("source"), it.get("reason")) for it in items[:3]]
        print(f"    全池失效-每日推荐: HTTP={code4}, elapsed={ms4}ms, "
              f"degraded={r4.get('degraded')}, items={len(items)}, sample={sample_reasons}")

        _, st3_res, _ = http_req("GET", "/api/admin/ai-models/status", token=admin_tk)
        print(f"    全池失效后模型池状态快照 (观察线性退避冷却):\n    {json.dumps(st3_res.get('data'), ensure_ascii=False, indent=2)}")

    finally:
        print("\n[4] 自动清理与恢复原始模型池配置...")
        for mid in disabled_ids:
            http_req("PUT", f"/api/admin/ai-models/{mid}/enabled?enabled=1", token=admin_tk)
        if temp_id is not None:
            http_req("DELETE", f"/api/admin/ai-models/{temp_id}", token=admin_tk)
        _, final_res, _ = http_req("GET", "/api/admin/ai-models", token=admin_tk)
        final_models = final_res.get("data", [])
        ok_restore = len(final_models) == len(base_models) and all(
            a["id"] == b["id"] and a["enabled"] == b["enabled"]
            for a, b in zip(final_models, base_models)
        )
        print(f"    恢复校验: {'✅ 完全一致' if ok_restore else '⚠️ 存在差异'} (模型数={len(final_models)})")


if __name__ == "__main__":
    try:
        main()
    except Exception as ex:
        print(f"执行异常: {ex}", file=sys.stderr)
        sys.exit(1)
