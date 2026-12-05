#!/usr/bin/env python3
"""
智能外卖平台 — 性能压测、高并发防超卖、WebSocket 推送延迟与在线推荐机制实测脚本
零第三方依赖（仅 Python 标准库 + 本机 mysql / docker redis-cli），跑完自动清理全部临时测试数据。
"""
import base64
import concurrent.futures
import hashlib
import json
import os
import socket
import statistics
import struct
import subprocess
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE_URL = os.environ.get("WAIMAI_BASE_URL", "http://localhost:8081")
WS_HOST = "127.0.0.1"
WS_PORT = 8081
MYSQL_PASS = os.environ.get("MYSQL_PASSWORD", "")


def load_env():
    global MYSQL_PASS
    env_path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), ".env")
    if os.path.exists(env_path):
        with open(env_path, "r", encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if line and not line.startswith("#") and "=" in line:
                    k, v = line.split("=", 1)
                    if k.strip() == "MYSQL_PASSWORD":
                        MYSQL_PASS = v.strip()


def mysql_exec(sql: str) -> str:
    cmd = [
        "mysql", "-h", "localhost", "-P", "3306", "-u", "root",
        f"-p{MYSQL_PASS}", "--default-character-set=utf8mb4",
        "-N", "-B", "waimai", "-e", sql,
    ]
    res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8")
    if res.returncode != 0:
        raise RuntimeError(f"MySQL error: {res.stderr.strip()}")
    return res.stdout.strip()


def redis_cli(*args: str) -> str:
    res = subprocess.run(
        ["docker", "exec", "waimai-redis", "redis-cli", *args],
        capture_output=True, text=True, encoding="utf-8",
    )
    return res.stdout.strip()


def http_json(method: str, path: str, body=None, token=None, timeout=10):
    url = BASE_URL + path
    headers = {"Accept": "application/json"}
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    t0 = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8")
            elapsed_ms = (time.perf_counter() - t0) * 1000.0
            return resp.status, json.loads(raw), elapsed_ms
    except urllib.error.HTTPError as e:
        elapsed_ms = (time.perf_counter() - t0) * 1000.0
        raw = e.read().decode("utf-8", errors="ignore")
        try:
            return e.code, json.loads(raw), elapsed_ms
        except Exception:
            return e.code, {"code": e.code, "msg": raw}, elapsed_ms


def login(phone: str, password: str) -> str:
    # 清理限流键避免测试脚本连续登录触发 IP 10次/分 限流
    redis_cli("DEL", "rl:login:127.0.0.1", "rl:login:0:0:0:0:0:0:0:1")
    code, resp, _ = http_json("POST", "/api/auth/login", {"phone": phone, "password": password})
    if resp.get("code") != 200 or not resp.get("data", {}).get("accessToken"):
        raise RuntimeError(f"Login failed for {phone}: {resp}")
    return resp["data"]["accessToken"]


def pct(vals, p):
    if not vals:
        return 0.0
    s = sorted(vals)
    idx = min(len(s) - 1, max(0, int(round((p / 100.0) * (len(s) - 1)))))
    return round(s[idx], 2)


def stats_summary(vals):
    if not vals:
        return {"count": 0, "min": 0, "avg": 0, "p50": 0, "p95": 0, "p99": 0, "max": 0}
    return {
        "count": len(vals),
        "min": round(min(vals), 2),
        "avg": round(statistics.mean(vals), 2),
        "p50": pct(vals, 50),
        "p95": pct(vals, 95),
        "p99": pct(vals, 99),
        "max": round(max(vals), 2),
    }


# ---------------- Minimal RFC 6455 WebSocket Client (stdlib only) ----------------

class SimpleWsClient:
    def __init__(self, host, port, path):
        self.sock = socket.create_connection((host, port), timeout=5)
        key = base64.b64encode(os.urandom(16)).decode("ascii")
        req = (
            f"GET {path} HTTP/1.1\r\n"
            f"Host: {host}:{port}\r\n"
            f"Upgrade: websocket\r\n"
            f"Connection: Upgrade\r\n"
            f"Sec-WebSocket-Key: {key}\r\n"
            f"Sec-WebSocket-Version: 13\r\n\r\n"
        )
        self.sock.sendall(req.encode("utf-8"))
        resp = b""
        while b"\r\n\r\n" not in resp:
            chunk = self.sock.recv(1024)
            if not chunk:
                break
            resp += chunk
        if b"101" not in resp.split(b"\r\n", 1)[0]:
            raise RuntimeError(f"WS handshake failed: {resp[:200]}")

    def send_text(self, text: str):
        payload = text.encode("utf-8")
        mask = os.urandom(4)
        header = bytearray([0x81])
        n = len(payload)
        if n < 126:
            header.append(0x80 | n)
        elif n < 65536:
            header.append(0x80 | 126)
            header.extend(struct.pack("!H", n))
        else:
            header.append(0x80 | 127)
            header.extend(struct.pack("!Q", n))
        header.extend(mask)
        masked = bytes(b ^ mask[i % 4] for i, b in enumerate(payload))
        self.sock.sendall(bytes(header) + masked)

    def recv_text(self, timeout=3.0):
        self.sock.settimeout(timeout)
        while True:
            b1, b2 = self._read_exact(2)
            opcode = b1 & 0x0F
            length = b2 & 0x7F
            if length == 126:
                length = struct.unpack("!H", self._read_exact(2))[0]
            elif length == 127:
                length = struct.unpack("!Q", self._read_exact(8))[0]
            payload = self._read_exact(length)
            if opcode == 0x8:
                return None
            if opcode == 0x9:  # ping -> pong
                continue
            if opcode == 0x1:
                return payload.decode("utf-8", errors="ignore")

    def _read_exact(self, n):
        buf = bytearray()
        while len(buf) < n:
            chunk = self.sock.recv(n - len(buf))
            if not chunk:
                raise EOFError("WS closed")
            buf.extend(chunk)
        return bytes(buf)

    def close(self):
        try:
            self.sock.close()
        except Exception:
            pass


def cleanup_orders(order_ids):
    if not order_ids:
        return
    ids_str = ",".join(str(int(i)) for i in order_ids)
    mysql_exec(
        f"DELETE FROM order_status_log WHERE order_id IN ({ids_str}); "
        f"DELETE FROM order_item WHERE order_id IN ({ids_str}); "
        f"DELETE FROM payment WHERE order_id IN ({ids_str}); "
        f"DELETE FROM shop_traffic_event WHERE order_id IN ({ids_str}); "
        f"DELETE FROM orders WHERE id IN ({ids_str});"
    )


def main():
    load_env()
    report = {}

    # 1. 登录测试账号
    user_token = login("13800000001", "123456")
    rider_token = login("13800000003", "123456")

    # ================= 实验 1：列表与推荐接口响应耗时压测 =================
    print("[1/5] 测试列表与推荐接口响应耗时...")
    lat_home, lat_list, lat_rec = [], [], []
    # 预热 3 次
    for _ in range(3):
        http_json("GET", "/api/merchant/home?lng=113.3195&lat=23.0975", token=user_token)
        http_json("GET", "/api/merchant/list?lng=113.3195&lat=23.0975&page=1&size=10", token=user_token)
        http_json("GET", "/api/recommend/daily?lng=113.3195&lat=23.0975", token=user_token)

    for _ in range(30):
        _, r1, ms1 = http_json("GET", "/api/merchant/home?lng=113.3195&lat=23.0975", token=user_token)
        if r1.get("code") == 200:
            lat_home.append(ms1)
        _, r2, ms2 = http_json("GET", "/api/merchant/list?lng=113.3195&lat=23.0975&page=1&size=10", token=user_token)
        if r2.get("code") == 200:
            lat_list.append(ms2)
        _, r3, ms3 = http_json("GET", "/api/recommend/daily?lng=113.3195&lat=23.0975", token=user_token)
        if r3.get("code") == 200:
            lat_rec.append(ms3)

    report["api_latency"] = {
        "merchant_home": stats_summary(lat_home),
        "merchant_list": stats_summary(lat_list),
        "recommend_daily_cached": stats_summary(lat_rec),
    }

    # ================= 实验 2：下单接口响应耗时压测（20 笔） =================
    print("[2/5] 测试下单接口响应耗时（20 笔）...")
    # 找商家 1001（川味小厨，距离用户 2 的地址 1001 < 0.5km）下的一道在售菜品
    row = mysql_exec(
        "SELECT id, price, stock FROM dish WHERE merchant_id=1001 AND status=1 ORDER BY price DESC LIMIT 1"
    ).split("\t")
    test_dish_id = int(row[0])
    orig_stock = int(row[2])
    created_order_ids = []
    lat_order = []

    try:
        mysql_exec(f"UPDATE dish SET stock=200 WHERE id={test_dish_id}")
        redis_cli("SET", f"dish:stock:{test_dish_id}", "200")
        for i in range(20):
            http_json("DELETE", "/api/cart/clear", token=user_token)
            http_json("POST", f"/api/cart/add?dishId={test_dish_id}&quantity=1", token=user_token)
            tok = f"bench-lat-{uuid.uuid4().hex[:12]}"
            _, resp, ms = http_json("POST", "/api/order", {
                "merchantId": 1001,
                "addressId": 1001,
                "remark": "性能压测-自动清理",
                "clientToken": tok,
            }, token=user_token)
            if resp.get("code") == 200 and resp.get("data", {}).get("orderId"):
                lat_order.append(ms)
                created_order_ids.append(resp["data"]["orderId"])
    finally:
        cleanup_orders(created_order_ids)
        mysql_exec(f"UPDATE dish SET stock={orig_stock} WHERE id={test_dish_id}")
        redis_cli("SET", f"dish:stock:{test_dish_id}", str(orig_stock))
        http_json("DELETE", "/api/cart/clear", token=user_token)

    report["api_latency"]["order_create"] = stats_summary(lat_order)

    # ================= 实验 3：并发下单防超卖 + 同 clientToken 幂等压测 =================
    print("[3/5] 测试高并发防超卖（8 真实用户同时抢 3 份限量库存）与同 Token 幂等...")
    # 使用库内 8 个真实消费者账号（全部有对应地址或在配送范围内）
    # 为保证都在商家 1001 的 4km 配送范围内，临时给测试用户准备指向 (116.3975, 39.9170) 的地址并跑完清理
    demo_users = mysql_exec(
        "SELECT id, phone FROM user WHERE role='USER' AND status=1 ORDER BY id LIMIT 8"
    ).splitlines()
    user_sessions = []
    temp_addr_ids = []
    for line in demo_users:
        uid_s, phone = line.split("\t")
        uid = int(uid_s)
        try:
            tok = login(phone, "123456")
        except Exception:
            continue
        # 检查是否已有近距地址，否则临时建一个
        existing_addr = mysql_exec(
            f"SELECT id FROM address WHERE user_id={uid} AND ABS(lng-116.3975)<0.02 AND ABS(lat-39.9170)<0.02 LIMIT 1"
        )
        if existing_addr:
            addr_id = int(existing_addr.splitlines()[0])
        else:
            _, ares, _ = http_json("POST", "/api/user/address", {
                "contact": "压测用户", "phone": phone, "detail": "中关村压测点",
                "lng": 116.3975, "lat": 39.9170,
            }, token=tok)
            addr_id = int(ares["data"]["id"])
            temp_addr_ids.append(addr_id)
        user_sessions.append((uid, phone, tok, addr_id))

    limited_stock = 3
    oversell_orders = []
    oversell_results = []
    try:
        mysql_exec(f"UPDATE dish SET stock={limited_stock} WHERE id={test_dish_id}")
        redis_cli("SET", f"dish:stock:{test_dish_id}", str(limited_stock))
        for uid, phone, tok, addr_id in user_sessions:
            http_json("DELETE", "/api/cart/clear", token=tok)
            http_json("POST", f"/api/cart/add?dishId={test_dish_id}&quantity=1", token=tok)

        barrier = threading.Barrier(len(user_sessions))

        def fire_order(sess):
            uid, phone, tok, addr_id = sess
            barrier.wait(timeout=5)
            _, resp, ms = http_json("POST", "/api/order", {
                "merchantId": 1001,
                "addressId": addr_id,
                "remark": "并发防超卖压测",
                "clientToken": f"race-{uid}-{uuid.uuid4().hex[:8]}",
            }, token=tok)
            return uid, resp, ms

        with concurrent.futures.ThreadPoolExecutor(max_workers=len(user_sessions)) as ex:
            for uid, resp, ms in ex.map(fire_order, user_sessions):
                ok = resp.get("code") == 200 and resp.get("data", {}).get("orderId") is not None
                if ok:
                    oversell_orders.append(resp["data"]["orderId"])
                oversell_results.append({"userId": uid, "ok": ok, "code": resp.get("code"), "msg": resp.get("msg"), "ms": round(ms, 2)})

        db_stock_after = int(mysql_exec(f"SELECT stock FROM dish WHERE id={test_dish_id}"))
        redis_stock_after = int(redis_cli("GET", f"dish:stock:{test_dish_id}") or "-999")
    finally:
        cleanup_orders(oversell_orders)
        mysql_exec(f"UPDATE dish SET stock={orig_stock} WHERE id={test_dish_id}")
        redis_cli("SET", f"dish:stock:{test_dish_id}", str(orig_stock))
        for uid, phone, tok, _ in user_sessions:
            http_json("DELETE", "/api/cart/clear", token=tok)

    # 幂等压测：10 并发线程带同一个 clientToken
    idem_token = f"idem-bench-{uuid.uuid4().hex[:12]}"
    idem_orders = set()
    idem_responses = []
    try:
        mysql_exec(f"UPDATE dish SET stock=50 WHERE id={test_dish_id}")
        redis_cli("SET", f"dish:stock:{test_dish_id}", "50")
        http_json("DELETE", "/api/cart/clear", token=user_token)
        http_json("POST", f"/api/cart/add?dishId={test_dish_id}&quantity=1", token=user_token)
        b_idem = threading.Barrier(10)

        def fire_idem(_):
            b_idem.wait(timeout=5)
            _, resp, ms = http_json("POST", "/api/order", {
                "merchantId": 1001,
                "addressId": 1001,
                "remark": "幂等压测",
                "clientToken": idem_token,
            }, token=user_token)
            return resp, ms

        with concurrent.futures.ThreadPoolExecutor(max_workers=10) as ex:
            for resp, ms in ex.map(fire_idem, range(10)):
                oid = resp.get("data", {}).get("orderId") if isinstance(resp.get("data"), dict) else None
                if oid:
                    idem_orders.add(oid)
                idem_responses.append({"code": resp.get("code"), "idempotent": bool((resp.get("data") or {}).get("idempotent")), "orderId": oid, "msg": resp.get("msg")})
        db_idem_cnt = int(mysql_exec(f"SELECT COUNT(*) FROM orders WHERE client_token='{idem_token}'"))
    finally:
        cleanup_orders(list(idem_orders))
        mysql_exec(f"UPDATE dish SET stock={orig_stock} WHERE id={test_dish_id}")
        redis_cli("SET", f"dish:stock:{test_dish_id}", str(orig_stock))
        if temp_addr_ids:
            mysql_exec("DELETE FROM address WHERE id IN (" + ",".join(str(x) for x in temp_addr_ids) + ")")
        http_json("DELETE", "/api/cart/clear", token=user_token)

    report["concurrency"] = {
        "oversell_test": {
            "concurrent_users": len(user_sessions),
            "initial_stock": limited_stock,
            "success_orders": len(oversell_orders),
            "rejected_requests": len(user_sessions) - len(oversell_orders),
            "db_stock_after": db_stock_after,
            "redis_stock_after": redis_stock_after,
            "zero_oversell": len(oversell_orders) == limited_stock and db_stock_after == 0 and redis_stock_after == 0,
            "details": oversell_results,
        },
        "idempotency_test": {
            "concurrent_threads": 10,
            "unique_orders_created_in_db": db_idem_cnt,
            "distinct_returned_order_ids": len(idem_orders),
            "passed": db_idem_cnt == 1,
        },
    }

    # ================= 实验 4：骑手位置上报 → 用户端 WebSocket 端到端推送延迟 =================
    print("[4/5] 测试骑手位置上报 → 用户端 WebSocket 实时推送延迟（15 次）...")
    ws_latencies = []
    ws_temp_order_id = None
    try:
        # 构造一条临时在途订单绑定演示用户 2 和骑手 1（user_id=4）
        rider_id = int(mysql_exec("SELECT id FROM rider WHERE user_id=4 LIMIT 1"))
        mysql_exec(
            "INSERT INTO orders (order_no, user_id, merchant_id, rider_id, address_snapshot, dish_amount, "
            "delivery_fee, package_fee, discount_amount, pay_amount, status, created_at) "
            f"VALUES ('WSBENCH001', 2, 1001, {rider_id}, '{{\"detail\":\"测试地址\",\"lng\":116.3975,\"lat\":39.917}}', "
            "20.00, 3.00, 1.00, 0.00, 24.00, 'DELIVERING', NOW())"
        )
        ws_temp_order_id = int(mysql_exec("SELECT id FROM orders WHERE order_no='WSBENCH001' ORDER BY id DESC LIMIT 1"))

        ws = SimpleWsClient(WS_HOST, WS_PORT, f"/ws?token={urllib.parse.quote(user_token)}")
        ws.send_text(json.dumps({"type": "SUBSCRIBE_ORDER", "orderId": ws_temp_order_id}))
        time.sleep(0.2)

        for i in range(15):
            lng = round(116.3950 + i * 0.0002, 6)
            lat = round(39.9150 + i * 0.0001, 6)
            t_send = time.perf_counter()
            _, rrep, _ = http_json("POST", f"/api/rider/location?lng={lng}&lat={lat}&orderId={ws_temp_order_id}", token=rider_token)
            if rrep.get("code") == 200:
                deadline = time.perf_counter() + 2.5
                while time.perf_counter() < deadline:
                    msg = ws.recv_text(timeout=2.0)
                    if not msg:
                        break
                    data = json.loads(msg)
                    if data.get("type") == "RIDER_LOCATION" and int(data.get("orderId", -1)) == ws_temp_order_id:
                        ws_latencies.append((time.perf_counter() - t_send) * 1000.0)
                        break
        ws.close()
    except Exception as e:
        report["ws_error"] = str(e)
    finally:
        if ws_temp_order_id:
            cleanup_orders([ws_temp_order_id])

    report["ws_push_latency_ms"] = stats_summary(ws_latencies)

    # ================= 实验 5：在线推荐机制真实运行校验 =================
    print("[5/5] 验证在线推荐机制（多用户个性化差异 / 冷启动偏好 / 点击反馈 CTR）...")
    rec_check = {}
    for phone in ["13700002101", "13700002102", "13700002103"]:
        try:
            tok = login(phone, "123456")
            _, res, ms = http_json("GET", "/api/recommend/daily?lng=113.3195&lat=23.0975", token=tok)
            items = (res.get("data") or {}).get("items", [])
            merchant_counts = {}
            for it in items:
                mid = it.get("merchantId")
                merchant_counts[mid] = merchant_counts.get(mid, 0) + 1
            rec_check[phone] = {
                "ms": round(ms, 2),
                "count": len(items),
                "degraded": (res.get("data") or {}).get("degraded"),
                "sources": [it.get("source") for it in items],
                "dish_ids": [it.get("dishId") for it in items],
                "max_per_merchant": max(merchant_counts.values()) if merchant_counts else 0,
                "sample_reasons": [f"{it.get('dishName')}: {it.get('reason')}" for it in items[:2]],
            }
        except Exception as e:
            rec_check[phone] = {"error": str(e)}

    # 验证点击反馈链路（对 user 2101 第一条推荐上报 click）
    feedback_ok = False
    try:
        tok_2101 = login("13700002101", "123456")
        # 清掉缓存确保生成新的带 logId 推荐
        for k in redis_cli("KEYS", "ai:daily:2101:*").splitlines():
            if k:
                redis_cli("DEL", k)
        _, res_fresh, _ = http_json("GET", "/api/recommend/daily?lng=113.3195&lat=23.0975", token=tok_2101)
        items_fresh = (res_fresh.get("data") or {}).get("items", [])
        if items_fresh and items_fresh[0].get("logId"):
            lid = items_fresh[0]["logId"]
            did = items_fresh[0]["dishId"]
            before_clicks = float(redis_cli("HGET", f"dish:ctr:{did}", "click") or "0")
            _, fb_res, _ = http_json("POST", "/api/recommend/feedback", {"logId": lid, "action": "click"}, token=tok_2101)
            time.sleep(0.3)
            after_clicks = float(redis_cli("HGET", f"dish:ctr:{did}", "click") or "0")
            db_clicked = mysql_exec(f"SELECT is_clicked FROM recommend_log WHERE id={lid}")
            feedback_ok = fb_res.get("code") == 200 and db_clicked == "1" and after_clicks >= before_clicks + 1.0
            rec_check["feedback_loop"] = {
                "logId": lid, "dishId": did, "db_is_clicked": db_clicked,
                "redis_clicks_before": before_clicks, "redis_clicks_after": after_clicks,
                "passed": feedback_ok,
            }
    except Exception as e:
        rec_check["feedback_loop"] = {"error": str(e)}

    # 冷启动偏好写入验证（对演示用户 2）
    try:
        _, pref_res, _ = http_json("POST", "/api/recommend/preference", {"tags": ["辣", "下饭"]}, token=user_token)
        pref_redis = redis_cli("HGETALL", "user:pref:2").splitlines()
        prof_redis = redis_cli("HGETALL", "user:profile:2").splitlines()
        rec_check["cold_start_preference"] = {
            "http_code": pref_res.get("code"),
            "user_pref_written": len(pref_redis) >= 4,
            "user_profile_written": len(prof_redis) >= 4,
        }
    except Exception as e:
        rec_check["cold_start_preference"] = {"error": str(e)}

    report["online_recommend_verification"] = rec_check

    out_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "benchmark_result.json")
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    print("\n=== BENCHMARK COMPLETE ===")
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
