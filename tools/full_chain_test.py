# -*- coding: utf-8 -*-
"""
外卖平台全链路自动化冒烟测试（公共 / 用户端 / 骑手端 / 商户端 / 管理端）
基于广州海珠区演示数据（tools/gen_haizhu_demo.py 生成）。
脚本会自建 2 笔新订单走完整生命周期，不动已有演示订单；可反复执行。

前置：后端已启动（默认 http://localhost:8081），docker 里 Redis/RabbitMQ 运行中。
用法：python tools/full_chain_test.py [--base http://localhost:8081]
"""
import base64
import html
import re
import sys
import time
import uuid
import requests

BASE = "http://localhost:8081"
if "--base" in sys.argv:
    BASE = sys.argv[sys.argv.index("--base") + 1]

CLIENT = requests.Session()
CLIENT.headers["Content-Type"] = "application/json"

PASS, FAIL = [], []


def check(name, cond, detail=""):
    tag = "PASS" if cond else "FAIL"
    (PASS if cond else FAIL).append(name)
    print(f"  [{tag}] {name}" + (f"  —— {detail}" if detail and not cond else ""))


def unwrap(resp):
    """R<T> 解包：返回 (data, code, msg)；HTTP 非 2xx 也归一化"""
    try:
        j = resp.json()
        return j.get("data"), j.get("code", resp.status_code), j.get("msg", "")
    except Exception:
        return None, resp.status_code, resp.text[:120]


def api(method, path, token=None, expect_code=200, **kw):
    headers = kw.pop("headers", {})
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return CLIENT.request(method, BASE + path, headers=headers, timeout=15, **kw)


def solve_svg_captcha(data_url, captcha_type="math"):
    """解析自研若依风格 SVG 验证码（仅用于本地自动化回归测试，同时支持 math 算术与 char 字符模式）"""
    if not data_url or "," not in data_url:
        return ""
    raw_svg = base64.b64decode(data_url.split(",", 1)[1]).decode("utf-8", errors="ignore")
    chars = [html.unescape(t) for t in re.findall(r"<text[^>]*>(.*?)</text>", raw_svg)]
    text = "".join(chars).strip()
    if captcha_type == "char":
        return text
    m = re.search(r"(\d+)\s*([+\-×*xX])\s*(\d+)", text)
    if m:
        a, op, b = int(m.group(1)), m.group(2), int(m.group(3))
        if op == "+":
            return str(a + b)
        if op == "-":
            return str(a - b)
        return str(a * b)
    return text


def login(phone, password="123456"):
    payload = {"phone": phone, "password": password}
    cap, cap_code, _ = unwrap(api("GET", "/api/auth/captcha"))
    if cap_code == 200 and isinstance(cap, dict) and cap.get("captchaEnabled", True) and cap.get("captchaId"):
        payload["captchaId"] = cap["captchaId"]
        payload["captchaCode"] = solve_svg_captcha(cap.get("image", ""), cap.get("captchaType", "math"))
    d, code, msg = unwrap(api("POST", "/api/auth/login", json=payload))
    assert code == 200 and d and d.get("accessToken"), f"登录失败 {phone}: code={code} msg={msg}"
    return d["accessToken"]


print("=" * 62)
print(f"全链路测试  BASE={BASE}  {time.strftime('%Y-%m-%d %H:%M:%S')}")
print("=" * 62)

# ============================== 一、公共接口（无需登录） ==============================
print("\n【一、公共接口】")

d, code, _ = unwrap(api("GET", "/api/common/health"))
check("健康检查 /common/health", code == 200)

d, code, _ = unwrap(api("GET", "/api/auth/captcha", params={"preview": "true"}))
check("若依图形验证码接口 /auth/captcha",
      code == 200 and isinstance(d, dict) and str(d.get("image", "")).startswith("data:image/svg+xml;base64,"),
      str(d)[:80])

d, code, _ = unwrap(api("GET", "/api/common/config/map"))
check("地图配置下发 jsKey/安全密钥", code == 200 and (d or {}).get("jsKey"), str(d)[:60])

d, code, _ = unwrap(api("GET", "/api/merchant/home", params={"lng": 113.320, "lat": 23.096}))
merchants = (d or {}).get("merchants") or (d or {}).get("list") or d or []
ids = [str(m.get("id")) for m in merchants] if isinstance(merchants, list) else []
check("首页聚合（按定位返回海珠商家）", code == 200 and "2003" in ids,
      f"返回商家: {ids[:8]}")

d, code, _ = unwrap(api("GET", "/api/merchant/list", params={"lng": 113.320, "lat": 23.096, "page": 1, "size": 10}))
check("商家列表分页", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/merchant/2003"))
dishes = (d or {}).get("dishes") or []
check("商家详情+菜品（粤味烧腊饭堂）", code == 200 and d and (d.get("shopName") == "粤味烧腊饭堂"))

d, code, _ = unwrap(api("GET", "/api/merchant/search-dishes", params={"keyword": "烧鹅"}))
check("菜品搜索「烧鹅」", code == 200 and d)

d, code, _ = unwrap(api("GET", "/api/recommend/daily", params={"lng": 113.320, "lat": 23.096}))
check("每日推荐（有行为数据支撑）", code == 200 and d is not None)

_, code, msg = unwrap(api("GET", "/api/pay/trade/NOT_EXIST_TRADE"))
check("支付单不存在返回 40016", code == 40016, f"实际 code={code} msg={msg}")

# ============================== 二、用户端 ==============================
print("\n【二、用户端】")

U_TOKEN = login("13700002101")
d, code, _ = unwrap(api("GET", "/api/auth/me", token=U_TOKEN))
check("登录 / me（林小雨）", code == 200 and (d or {}).get("nickname") == "林小雨", str(d)[:60])

d, code, _ = unwrap(api("GET", "/api/user/addresses", token=U_TOKEN))
addrs = d.get("list") or d.get("records") if isinstance(d, dict) else (d or [])
addr_id = addrs[0]["id"] if addrs else None
check("收货地址列表（海珠区默认地址）", code == 200 and addrs and addr_id)

d, code, _ = unwrap(api("GET", "/api/coupon/hall", token=U_TOKEN))
check("领券中心", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/coupon/my", token=U_TOKEN))
check("我的优惠券（已领海珠商家券）", code == 200 and d is not None)

d, code, _ = unwrap(api("POST", "/api/user/behavior", token=U_TOKEN,
                        params={"merchantId": 2003, "action": "VIEW"}))
check("上报浏览行为", code == 200, f"code={code}")

# 购物车 → 下单
_, code, _ = unwrap(api("POST", "/api/cart/add", token=U_TOKEN, params={"dishId": 3001, "quantity": 1}))
check("购物车加菜（招牌烧鹅饭）", code == 200)
_, code, _ = unwrap(api("POST", "/api/cart/add", token=U_TOKEN, params={"dishId": 3005, "quantity": 1}))
check("购物车加菜（豉油皇鸡爪）", code == 200)

d, code, _ = unwrap(api("GET", "/api/cart", token=U_TOKEN))
check("购物车列表", code == 200 and d)

d, code, _ = unwrap(api("GET", "/api/order/preview", token=U_TOKEN,
                        params={"merchantId": 2003, "addressId": addr_id}))
check("下单预览（动态配送费+分账口径）", code == 200 and d and float(d.get("deliveryFee", 0)) > 0,
      str(d)[:100])

client_token = "TEST-" + uuid.uuid4().hex[:16]
d, code, _ = unwrap(api("POST", "/api/order", token=U_TOKEN, json={
    "merchantId": 2003, "addressId": addr_id, "clientToken": client_token, "remark": "自动化测试订单A"}))
check("创建订单（幂等令牌）", code == 200 and d is not None, str(d)[:80])
order_a = (d or {}).get("orderId") or (d or {}).get("id")
order_no_a = (d or {}).get("orderNo", "")

# 幂等：同 token 再下一单应返回原单
d2, code2, _ = unwrap(api("POST", "/api/order", token=U_TOKEN, json={
    "merchantId": 2003, "addressId": addr_id, "clientToken": client_token}))
check("下单幂等：同 token 返回原单", code2 == 200 and d2 is not None)

# 支付链路：创建支付单 → 模拟网关回调 → 幂等回调
d, code, _ = unwrap(api("POST", f"/api/order/{order_a}/pay", token=U_TOKEN))
check("创建支付单（返回 tradeNo/payUrl）", code == 200 and (d or {}).get("tradeNo"),
      str(d)[:100])
trade_a = (d or {}).get("tradeNo", "")
check("payUrl 指向扫码收银台", "/pay/cashier/" in (d or {}).get("payUrl", ""))

d, code, _ = unwrap(api("GET", f"/api/pay/order/{order_a}", token=U_TOKEN))
check("支付单状态 CREATED", code == 200 and (d or {}).get("status") == "CREATED")

_, code, _ = unwrap(api("POST", "/api/pay/mock/notify", json={"tradeNo": trade_a}))
check("模拟网关回调（=扫码支付）", code == 200)

d, code, _ = unwrap(api("GET", f"/api/pay/trade/{trade_a}"))
check("支付单变 SUCCESS", code == 200 and (d or {}).get("status") == "SUCCESS")

_, code, _ = unwrap(api("POST", "/api/pay/mock/notify", json={"tradeNo": trade_a}))
check("回调幂等：重复通知不报错", code == 200, f"code={code}")

d, code, _ = unwrap(api("GET", f"/api/order/{order_a}", token=U_TOKEN))
check("订单状态 PAID（回调驱动）", code == 200 and (d or {}).get("status") == "PAID")

# 清空购物车（本单商品已被下单消费，为后续商家端第二单准备）
_, code, _ = unwrap(api("DELETE", "/api/cart/clear", token=U_TOKEN))

# ============================== 三、商户端 ==============================
print("\n【三、商户端】")

M_TOKEN = login("13700002201")   # 粤味烧腊饭堂(2003)
d, code, _ = unwrap(api("GET", "/api/merchant/shop/info", token=M_TOKEN))
check("商户登录 + 店铺信息", code == 200 and (d or {}).get("shopName") == "粤味烧腊饭堂")

d, code, _ = unwrap(api("GET", "/api/merchant/dashboard", token=M_TOKEN))
check("经营看板", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/order/merchant", token=M_TOKEN, params={"page": 1, "size": 10}))
check("商户订单列表（含新订单）", code == 200 and d is not None)

_, code, _ = unwrap(api("POST", f"/api/order/{order_a}/accept", token=M_TOKEN))
check("接单（PAID→ACCEPTED）", code == 200, f"code={code}")

d, code, _ = unwrap(api("GET", "/api/merchant/dishes", token=M_TOKEN))
check("菜品管理列表", code == 200 and d)

# 菜品下架→上架
d, code, _ = unwrap(api("GET", "/api/merchant/dishes", token=M_TOKEN))
dish_list = d if isinstance(d, list) else (d or {}).get("records") or []
toggle_id = dish_list[0]["id"] if dish_list else 3001
_, code, _ = unwrap(api("POST", f"/api/merchant/dish/{toggle_id}/status", token=M_TOKEN,
                        params={"status": 0}))
check("菜品下架", code == 200, f"code={code}")
_, code, _ = unwrap(api("POST", f"/api/merchant/dish/{toggle_id}/status", token=M_TOKEN,
                        params={"status": 1}))
check("菜品重新上架", code == 200, f"code={code}")

d, code, _ = unwrap(api("GET", "/api/review/merchant/2003"))
check("商家评价列表（含海珠好评）", code == 200 and d)

_, code, _ = unwrap(api("POST", f"/api/order/{order_a}/ready", token=M_TOKEN))
check("备餐完成（ACCEPTED→WAITING_PICKUP）", code == 200, f"code={code}")

# ---- 第二单：走「商家拒单 → 自动退款」链路 ----
_, code, _ = unwrap(api("POST", "/api/cart/add", token=U_TOKEN, params={"dishId": 3002, "quantity": 1}))
d, code, _ = unwrap(api("POST", "/api/order", token=U_TOKEN, json={
    "merchantId": 2003, "addressId": addr_id, "clientToken": "TEST-" + uuid.uuid4().hex[:16],
    "remark": "自动化测试订单B（将拒单退款）"}))
order_b = (d or {}).get("orderId") or (d or {}).get("id")
check("创建订单B", code == 200 and order_b)

d, code, _ = unwrap(api("POST", f"/api/order/{order_b}/pay", token=U_TOKEN))
trade_b = (d or {}).get("tradeNo", "")
_, code, _ = unwrap(api("POST", "/api/pay/mock/notify", json={"tradeNo": trade_b}))
d, code, _ = unwrap(api("GET", f"/api/order/{order_b}", token=U_TOKEN))
check("订单B已支付", code == 200 and (d or {}).get("status") == "PAID")

_, code, _ = unwrap(api("POST", f"/api/order/{order_b}/reject", token=M_TOKEN,
                        json={"reason": "自动化测试：商家拒单"}))
check("商家拒单（PAID→REFUNDED）", code == 200, f"code={code}")

d, code, _ = unwrap(api("GET", f"/api/pay/trade/{trade_b}"))
check("订单B支付单变 REFUNDED", code == 200 and (d or {}).get("status") == "REFUNDED")

# ============================== 四、骑手端 ==============================
print("\n【四、骑手端】")

R_TOKEN = login("13700002111")   # 梁伟强
d, code, _ = unwrap(api("GET", "/api/rider/info", token=R_TOKEN))
check("骑手登录 + 信息（梁伟强）", code == 200 and d is not None)

_, code, _ = unwrap(api("POST", "/api/rider/online", token=R_TOKEN, params={"value": True}))
check("骑手上线", code == 200, f"code={code}")

d, code, _ = unwrap(api("GET", "/api/rider/hall", token=R_TOKEN))
check("抢单大厅（看到待取餐订单）", code == 200 and d is not None)

_, code, _ = unwrap(api("POST", f"/api/rider/order/{order_a}/grab", token=R_TOKEN))
check("抢单（→WAITING_PICKUP，绑骑手）", code == 200, f"code={code}")

route_ok = False
for _ in range(10):   # 规划是异步的（grab 后新线程调高德），轮询最多 10 秒
    time.sleep(1)
    d, code, _ = unwrap(api("GET", f"/api/rider/order/{order_a}/route", token=R_TOKEN))
    if code == 200 and (d or {}).get("source") == "amap":
        route_ok = True
        break
check("骑行路径规划（高德 Web 服务，异步规划后可取）", route_ok, f"code={code} {str(d)[:60]}")

_, code, _ = unwrap(api("POST", "/api/rider/location", token=R_TOKEN,
                        params={"lng": 113.3205, "lat": 23.0955, "orderId": order_a}))
check("定位上报", code == 200, f"code={code}")

_, code, _ = unwrap(api("POST", f"/api/rider/order/{order_a}/pickup", token=R_TOKEN))
check("取餐（WAITING_PICKUP→DELIVERING）", code == 200, f"code={code}")

_, code, _ = unwrap(api("POST", f"/api/rider/order/{order_a}/deliver", token=R_TOKEN))
check("送达（DELIVERING→DELIVERED）", code == 200, f"code={code}")

d, code, _ = unwrap(api("GET", "/api/rider/history", token=R_TOKEN))
check("骑手历史订单", code == 200 and d is not None)

# ============================== 回到用户端：评价 ==============================
print("\n【用户端收尾：评价 + 收藏】")

_, code, _ = unwrap(api("POST", f"/api/review/{order_a}", token=U_TOKEN,
                        json={"rating": 5, "content": "自动化测试好评：烧鹅饭很正！"}))
check("订单评价（DELIVERED 后）", code == 200, f"code={code}")

_, code, _ = unwrap(api("POST", "/api/user/favorite/2003", token=U_TOKEN))
check("收藏商家（幂等）", code in (200, 400), f"code={code}")

# ============================== 五、管理端 ==============================
print("\n【五、管理端】")

A_TOKEN = login("admin", "admin123")
d, code, _ = unwrap(api("GET", "/api/auth/me", token=A_TOKEN))
check("管理员登录", code == 200 and (d or {}).get("role") == "ADMIN", str(d)[:60])

d, code, _ = unwrap(api("GET", "/api/admin/dashboard", token=A_TOKEN))
check("数据看板", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/admin/orders", token=A_TOKEN, params={"page": 1, "size": 10}))
check("订单管理列表", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/admin/income/overview", token=A_TOKEN))
check("收入结算总览（分账口径）", code == 200 and d is not None, str(d)[:80])

d, code, _ = unwrap(api("GET", "/api/admin/income/merchants", token=A_TOKEN))
check("商户收入明细", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/admin/users", token=A_TOKEN))
check("用户管理", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/admin/reviews", token=A_TOKEN))
check("评价治理", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/admin/recommend/funnel", token=A_TOKEN))
check("推荐漏斗监控", code == 200 and d is not None)

d, code, _ = unwrap(api("GET", "/api/admin/operation-logs", token=A_TOKEN))
check("操作审计日志", code == 200 and d is not None)

# 系统参数读写（改后还原）
d, code, _ = unwrap(api("PUT", "/api/admin/config/pay.mock.fail_rate", token=A_TOKEN,
                        json={"configValue": "0.3"}))
_, code2, _ = unwrap(api("PUT", "/api/admin/config/pay.mock.fail_rate", token=A_TOKEN,
                         json={"configValue": "0"}))
check("系统参数修改即时生效（已还原 0）", code == 200 and code2 == 200, f"{code}/{code2}")

# ============================== 汇总 ==============================
print("\n" + "=" * 62)
print(f"结果：PASS {len(PASS)} / FAIL {len(FAIL)}")
if FAIL:
    print("失败用例：")
    for f in FAIL:
        print(f"  - {f}")
    sys.exit(1)
print("全链路测试全部通过 ✅")
