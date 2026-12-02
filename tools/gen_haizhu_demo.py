# -*- coding: utf-8 -*-
"""
广州海珠区全链路演示数据生成器（中心：客村/广州塔一带 113.320, 23.096）
生成：6 商家(+菜品) / 4 用户(+地址) / 3 骑手(+轨迹) / ~21 订单(覆盖全部状态) / 评价 / 优惠券 / 行为数据
幂等：重复执行先清理旧数据（ID 段 2001+，order_no HZ 前缀，手机号 1370000xxxx）
用法：python tools/gen_haizhu_demo.py
"""
import math
import random
import pymysql
from datetime import datetime, timedelta

random.seed(2026)

DB = dict(host="localhost", port=3306, user="root",
          password="qaz84883233", database="waimai", charset="utf8mb4")

CENTER = (113.3200, 23.0960)          # 海珠区客村一带
HASH_123456 = "$2a$10$hTQEy9P8TDieMk0cZ1GZmOrSplCpd7cMFSL/lsVuLzO5DcegIMz.2"  # 123456

# ---------------- 基础工具 ----------------

def hav_km(a, b):
    lng1, lat1, lng2, lat2 = map(math.radians, [a[0], a[1], b[0], b[1]])
    dlng, dlat = lng2 - lng1, lat2 - lat1
    h = math.sin(dlat / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin(dlng / 2) ** 2
    return 2 * 6371.0 * math.asin(math.sqrt(h))

def delivery_fee_km(d):
    """与 sys_config 同口径：起步 3 + max(0, d-1) * 1.5，不封顶"""
    fee = 3.0 + max(0.0, d - 1.0) * 1.5
    return round(min(fee, 20.0), 2)

NOW = datetime.now()

def ago(minutes):
    return (NOW - timedelta(minutes=minutes)).strftime("%Y-%m-%d %H:%M:%S")

# ---------------- 数据定义 ----------------

MERCHANTS = [
    # (uid, shop, cat_id, phone尾, lng, lat, address, notice, rating, sales, pkg)
    (2003, "粤味烧腊饭堂", 1, "201", 113.2610, 23.0985, "广州市海珠区工业大道北91号", "招牌烧鹅饭每日限量30份，欢迎堂食外卖", 4.8, 1860, 1.5),
    (2004, "湘聚楼·湖南小炒", 2, "202", 113.3220, 23.0930, "广州市海珠区新港中路397号", "湘西土匪鸭，够辣够味", 4.7, 980, 2.0),
    (2005, "广式肠粉王", 6, "203", 113.2790, 23.0925, "广州市海珠区江南西路紫玉大街", "石磨肠粉，现拉现蒸", 4.9, 2400, 1.0),
    (2006, "茶理一生·鲜奶茶", 4, "204", 113.3230, 23.1010, "广州市海珠区艺苑路东泛酒店首层", "当季鲜果茶，第二杯半价", 4.6, 3150, 1.0),
    (2007, "麻辣研究所·冒菜", 5, "205", 113.2870, 23.0935, "广州市海珠区宝业路18号", "一人食冒菜，荤素自选", 4.7, 1320, 2.0),
    (2008, "琶洲轻食·炸鸡沙拉", 3, "206", 113.3550, 23.0980, "广州市海珠区琶洲大道东1号", "低卡轻食与美式炸鸡兼得", 4.8, 760, 1.5),
]

# 每家 (分类名, [(菜名, 价格, 描述, tags, recommend)])
DISHES = {
    2003: [("烧腊饭", [
        ("招牌烧鹅饭", 32.0, "脆皮烧鹅配丝苗米饭", "招牌,热销", 1),
        ("蜜汁叉烧饭", 26.0, "半肥瘦叉烧，蜜汁浇饭", "热销", 1),
        ("白切鸡饭", 24.0, "清远鸡白切，姜葱蓉蘸料", "", 0),
        ("烧鸭例牌", 42.0, "半只烧鸭，配酸梅酱", "招牌", 0)]),
        ("小食", [
        ("豉油皇鸡爪", 12.0, "卤水鸡爪", "", 0),
        ("例汤(猪骨菜干)", 6.0, "每日现煲", "", 0)])],
    2004: [("热炒", [
        ("湘西土匪鸭", 48.0, "干锅做法，香辣入味", "招牌,辣", 1),
        ("小炒黄牛肉", 42.0, "嫩牛肉配小米椒", "热销", 1),
        ("农家小炒肉", 28.0, "螺丝椒炒五花肉", "辣", 0),
        ("紫苏炒田螺", 32.0, "夜宵必备", "辣", 0)]),
        ("主食", [
        ("紫砂煲仔饭", 22.0, "腊味煲仔饭", "", 0),
        ("白米饭", 2.0, "东北大米", "", 0)])],
    2005: [("肠粉", [
        ("鲜虾肠粉", 18.0, "整只大虾，豉油鲜甜", "招牌,热销", 1),
        ("牛肉肠粉", 15.0, "滑嫩牛肉馅", "热销", 1),
        ("鸡蛋瘦肉肠", 12.0, "经典组合", "", 0),
        ("斋肠粉", 8.0, "纯米浆，米香浓郁", "", 0)]),
        ("粥粉面", [
        ("艇仔粥", 14.0, "料足绵滑", "", 0),
        ("云吞面", 16.0, "竹升面配鲜虾云吞", "", 0)])],
    2006: [("鲜奶茶", [
        ("茉莉奶绿(大杯)", 16.0, "茉莉初雪茶底", "招牌,热销", 1),
        ("烤黑糖珍珠鲜奶", 18.0, "手熬黑糖珍珠", "热销", 1),
        ("抹茶拿铁", 17.0, "宇治抹茶", "", 0)]),
        ("果茶", [
        ("满杯百香果", 14.0, "双重百香果", "", 0),
        ("多肉葡萄", 19.0, "现剥葡萄+芝士奶盖", "招牌", 1),
        ("柠檬茶(鸭屎香)", 13.0, "潮汕鸭屎香柠檬茶", "热销", 0)])],
    2007: [("冒菜", [
        ("招牌冒菜套餐", 34.0, "荤素搭配，微辣", "招牌", 1),
        ("牛肉冒菜", 38.0, "吊龙牛肉", "辣,热销", 1),
        ("素菜冒菜", 22.0, "时蔬拼盘", "", 0)]),
        ("小吃", [
        ("冰粉", 8.0, "红糖冰粉解辣", "", 0),
        ("现炸酥肉", 15.0, "花椒味酥肉", "热销", 0)])],
    2008: [("炸鸡", [
        ("蜂蜜芥末炸鸡(半只)", 36.0, "韩式甜辣蜂蜜芥末酱", "招牌,热销", 1),
        ("香辣炸鸡翅(4只)", 22.0, "外脆里嫩", "热销", 0),
        ("无骨炸鸡桶", 39.0, "大块鸡腿肉", "", 0)]),
        ("轻食沙拉", [
        ("鸡胸肉牛油果沙拉", 28.0, "低卡健身餐", "轻食", 1),
        ("凯撒沙拉", 24.0, "经典凯撒酱", "", 0)])],
}

USERS = [
    (2101, "13700002101", "林小雨", 113.3195, 23.0975, "广州市海珠区新港中路丽影广场C座", 1),
    (2102, "13700002102", "陈嘉豪", 113.3170, 23.0990, "广州市海珠区敦和路189号大院", 1),
    (2103, "13700002103", "苏晓婷", 113.3210, 23.0945, "广州市海珠区下渡路东村小区", 1),
    (2104, "13700002104", "黄志明", 113.3180, 23.1020, "广州市海珠区阅江路珠江帝景苑", 1),
]

RIDERS = [
    (2111, "13700002111", "梁伟强", 113.3190, 23.0950),
    (2112, "13700002112", "郭志坚", 113.3230, 23.0990),
    (2113, "13700002113", "冯永康", 113.3160, 23.0980),
]

REVIEW_TEXTS = [
    (5, "出餐快味道正，包装也很严实，五星好评！", 0.92),
    (5, "和堂食一样好吃，配送小哥也很准时，回购了", 0.89),
    (4, "整体不错，分量足，就是汤洒了一点点", 0.62),
    (5, "招牌菜名不虚传，家人都说好吃", 0.94),
    (4, "味道可以，配送稍微慢了几分钟", 0.55),
    (3, "一般般吧，酱汁给少了，希望改进", 0.18),
    (5, "二次回购，高峰期也很准时，好评", 0.90),
]

# 订单计划：(status, user_idx, merchant_idx, 菜品索引(该商家菜单扁平序), 份数[], 用券与否)
# 注意：各商家菜品数 2003=6 / 2004=6 / 2005=6 / 2006=7 / 2007=5 / 2008=5；
# 用券订单只允许出现在 2003(满25减4) 和 2006(满40减8)
ORDER_PLAN = [
    # 待支付（用户可走二维码支付流程）
    ("PENDING_PAYMENT", 0, 0, [0, 4], [1, 1], False),
    ("PENDING_PAYMENT", 2, 3, [0, 5], [1, 1], False),
    # 已支付（商家可接单/拒单）
    ("PAID", 1, 1, [0, 5], [1, 2], False),
    ("PAID", 2, 4, [0, 3], [1, 1], False),
    ("PAID", 3, 5, [0], [2], False),
    # 已接单备餐中
    ("ACCEPTED", 0, 2, [0, 3], [2, 1], False),
    ("ACCEPTED", 1, 3, [0, 5], [1, 1], False),
    # 待取餐（骑手可抢）
    ("WAITING_PICKUP", 2, 0, [0, 5], [1, 1], False),
    ("WAITING_PICKUP", 3, 2, [0, 4], [1, 1], False),
    # 配送中（含轨迹）
    ("DELIVERING", 0, 1, [0, 5, 1], [1, 1, 1], False),
    ("DELIVERING", 1, 4, [0, 3], [1, 1], False),
    ("DELIVERING", 2, 5, [0, 4], [1, 1], False),
    # 已送达（可评价，其中 2 单已带评价）
    ("DELIVERED", 0, 0, [0, 4], [2, 2], True),
    ("DELIVERED", 1, 1, [0, 2], [1, 1], False),
    ("DELIVERED", 2, 3, [0, 2, 5], [1, 1, 1], False),
    ("DELIVERED", 3, 2, [0, 5], [1, 1], False),
    ("DELIVERED", 1, 5, [0, 3], [1, 2], False),
    # 已取消 / 已退款
    ("CANCELLED", 2, 1, [0], [1], False),
    ("CANCELLED", 3, 4, [0, 3], [1, 1], False),
    ("REFUNDED", 0, 4, [0], [1], False),
    ("REFUNDED", 3, 3, [0, 4], [1, 1], False),
]

M_RATE, R_RATE = 0.10, 0.05   # 与 sys_config commission.* 一致

# ---------------- 执行 ----------------

def main():
    conn = pymysql.connect(**DB)
    cur = conn.cursor()
    orders_meta = []

    def exec(sql, args=None):
        if args:
            cur.execute(sql, args)
        else:
            cur.execute(sql)  # SQL 含 LIKE 'HZ%' 等字面 %，不能走 pymysql 格式化

    # ---------- 0. 清理旧数据（幂等重跑） ----------
    exec("DELETE FROM user_behavior WHERE user_id BETWEEN 2101 AND 2104")
    exec("DELETE FROM favorite WHERE user_id BETWEEN 2101 AND 2104")
    exec("DELETE FROM review WHERE user_id BETWEEN 2101 AND 2104")
    exec("DELETE FROM order_status_log WHERE order_id IN (SELECT id FROM orders WHERE order_no LIKE 'HZ%')")
    exec("DELETE FROM order_item WHERE order_id IN (SELECT id FROM orders WHERE order_no LIKE 'HZ%')")
    exec("DELETE FROM rider_location WHERE rider_id BETWEEN 2111 AND 2113")
    exec("DELETE FROM orders WHERE order_no LIKE 'HZ%'")
    exec("DELETE FROM user_coupon WHERE user_id BETWEEN 2101 AND 2104")
    exec("DELETE FROM coupon WHERE merchant_id BETWEEN 2003 AND 2008")
    exec("DELETE FROM dish WHERE merchant_id BETWEEN 2003 AND 2008")
    exec("DELETE FROM dish_category WHERE merchant_id BETWEEN 2003 AND 2008")
    exec("DELETE FROM merchant WHERE id BETWEEN 2003 AND 2008")
    exec("DELETE FROM rider WHERE id BETWEEN 2111 AND 2113")
    exec("DELETE FROM address WHERE user_id BETWEEN 2101 AND 2104")
    exec("DELETE FROM user WHERE id BETWEEN 2003 AND 2008 OR id BETWEEN 2101 AND 2113")

    # ---------- 1. 商家账号 + 商家 ----------
    for uid, shop, cat, tail, lng, lat, addr, notice, rating, sales, pkg in MERCHANTS:
        exec("INSERT INTO user (id, phone, password_hash, nickname, role) VALUES (%s,%s,%s,%s,'MERCHANT')",
             (uid, "13700002" + tail, HASH_123456, shop))
        exec("""INSERT INTO merchant (id, user_id, shop_name, category_id, phone, address, lng, lat,
                notice, rating, monthly_sales, business_hours, min_order_amount, delivery_fee,
                delivery_radius_km, package_fee, open_status, audit_status)
                VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,'09:00-22:00',20.00,3.00,NULL,%s,1,1)""",
             (uid, uid, shop, cat, "020-8755" + tail, addr, lng, lat, notice, rating, sales, pkg))
        if uid in (2003, 2008):  # 太古仓/琶洲距中心 5~6km，超出平台默认 5km 半径 → 单独设大（演示「商家自定义配送范围」）
            exec("UPDATE merchant SET delivery_radius_km=7.00 WHERE id=%s", (uid,))

    # ---------- 2. 菜品分类 + 菜品 ----------
    dish_id_map = {}   # merchant_id -> [dish_id 按菜单扁平序]
    did = 3001
    for uid, shop, cat, tail, lng, lat, addr, notice, rating, sales, pkg in MERCHANTS:
        for sort, (cat_name, items) in enumerate(DISHES[uid], start=1):
            exec("INSERT INTO dish_category (id, merchant_id, name, sort) VALUES (%s,%s,%s,%s)",
                 (did + 100, uid, cat_name, sort))
            for (name, price, desc, tags, rec) in items:
                exec("""INSERT INTO dish (id, merchant_id, category_id, name, description, price,
                        original_price, stock, monthly_sales, rating, tags, is_recommend, status)
                        VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,1)""",
                     (did, uid, did + 100, name, desc, price, round(price * 1.2, 2),
                      random.randint(60, 120), random.randint(80, 900),
                      round(random.uniform(4.5, 5.0), 1), tags, rec))
                dish_id_map.setdefault(uid, []).append(did)
                did += 1
        did += 200

    # ---------- 3. 用户 + 地址 ----------
    for uid, phone, nick, lng, lat, detail, isdef in USERS:
        exec("INSERT INTO user (id, phone, password_hash, nickname, role) VALUES (%s,%s,%s,%s,'USER')",
             (uid, phone, HASH_123456, nick))
        exec("""INSERT INTO address (user_id, contact, phone, gender, province, city, district, detail,
                lng, lat, tag, is_default) VALUES (%s,%s,%s,1,'广东省','广州市','海珠区',%s,%s,%s,'家',%s)""",
             (uid, nick, phone, detail, lng, lat, isdef))

    # ---------- 4. 骑手 ----------
    for uid, phone, name, lng, lat in RIDERS:
        exec("INSERT INTO user (id, phone, password_hash, nickname, role) VALUES (%s,%s,%s,%s,'RIDER')",
             (uid, phone, HASH_123456, name))
        exec("""INSERT INTO rider (id, user_id, real_name, phone, vehicle, audit_status, work_status, today_orders)
                VALUES (%s,%s,%s,%s,'电动车',1,1,%s)""", (uid, uid, name, phone, random.randint(5, 20)))
        # 附近初始轨迹点（近 30 分钟）
        for k in range(4):
            exec("""INSERT INTO rider_location (rider_id, lng, lat, created_at) VALUES (%s,%s,%s,%s)""",
                 (uid, round(lng + random.uniform(-0.002, 0.002), 6),
                  round(lat + random.uniform(-0.002, 0.002), 6), ago(random.randint(3, 30))))

    # ---------- 5. 优惠券 + 用户领券 ----------
    coupon_ids = {}
    for mid, (total, cut, thr) in {2003: (50, 4, 25), 2006: (30, 8, 40)}.items():
        exec("""INSERT INTO coupon (merchant_id, name, type, threshold_amount, discount_amount,
                total_count, received_count, per_user_limit, start_time, end_time, status)
                VALUES (%s,%s,1,%s,%s,%s,%s,1,%s,%s,1)""",
             (mid, f"满{thr}减{cut}", thr, cut, total, min(6, total), ago(2000), ago(-600)))
        coupon_ids[mid] = cur.lastrowid
    for uid, _p, _n, _lng, _lat, _d, _i in USERS:
        exec("INSERT INTO user_coupon (coupon_id, user_id, status, received_at) VALUES (%s,%s,0,%s)",
             (coupon_ids[2003], uid, ago(1000)))
    exec("INSERT INTO user_coupon (coupon_id, user_id, status, received_at) VALUES (%s,2101,0,%s)",
         (coupon_ids[2006], ago(900)))

    # ---------- 6. 订单全链路 ----------
    oid = 5001
    no_seq = 1
    delivered_reviews = 0
    for (status, u_idx, m_idx, dish_sel, qtys, use_coupon) in ORDER_PLAN:
        uid = USERS[u_idx][0]
        mid = MERCHANTS[m_idx][0]
        mlng, mlat = MERCHANTS[m_idx][4], MERCHANTS[m_idx][5]
        addr_row = USERS[u_idx]
        ulng, ulat = addr_row[3], addr_row[4]
        dist = round(hav_km((mlng, mlat), (ulng, ulat)), 3)
        dfee = delivery_fee_km(dist)
        pkg = MERCHANTS[m_idx][10]

        items = []
        dish_amount = 0.0
        seq = dish_sel
        for di, q in zip(seq, qtys):
            d_id = dish_id_map[mid][di]
            exec("SELECT name, price FROM dish WHERE id=%s", (d_id,))
            dname, dprice = cur.fetchone()
            items.append((d_id, dname, dprice, q))
            dish_amount += float(dprice) * q
        dish_amount = round(dish_amount, 2)

        discount = 0.0
        coupon_row_id = None
        if use_coupon:
            thr = 25 if mid == 2003 else 40
            cut = 4 if mid == 2003 else 8
            if dish_amount >= thr:
                discount = float(cut)
                exec("SELECT id FROM user_coupon WHERE user_id=%s AND status=0 LIMIT 1", (uid,))
                row = cur.fetchone()
                if row:
                    coupon_row_id = row[0]

        pay = round(max(0.01, dish_amount + dfee + pkg - discount), 2)
        turnover = round(dish_amount + pkg - discount, 2)                       # 营业额=菜品+打包-优惠
        m_inc = round(turnover * (1 - M_RATE), 2)                               # 商家实收
        r_inc = round(dfee * (1 - R_RATE), 2)                                   # 骑手实收
        p_inc = round(turnover + dfee - m_inc - r_inc, 2)                       # 平台=减法兜底

        addr_json = ('{"lng":%.6f,"lat":%.6f,"phone":"%s","contact":"%s","detail":"%s"}'
                     % (ulng, ulat, addr_row[1], addr_row[2], addr_row[5]))

        order_no = "HZ%s%04d" % (NOW.strftime("%Y%m%d"), no_seq); no_seq += 1
        age = random.randint(20, 4300)
        created = ago(age)
        pay_t = accept_t = pickup_t = deliv_t = None
        cancel_reason = cancel_by = None
        if status != "PENDING_PAYMENT":
            pay_t = ago(age - 2)
        if status in ("ACCEPTED", "WAITING_PICKUP", "DELIVERING", "DELIVERED"):
            accept_t = ago(age - 6)
        if status in ("WAITING_PICKUP", "DELIVERING", "DELIVERED"):
            pickup_t = ago(age - 12)
        if status == "DELIVERED":
            deliv_t = ago(age - 30)
        if status == "CANCELLED":
            cancel_reason, cancel_by = "用户主动取消", "USER"
        if status == "REFUNDED":
            cancel_reason, cancel_by = "商家拒单（商品售罄），自动全额退款", "MERCHANT"

        rider_id = None
        if status in ("DELIVERING", "DELIVERED"):
            rider_id = RIDERS[random.randint(0, 2)][0]

        exec("""INSERT INTO orders (id, order_no, user_id, merchant_id, rider_id, address_snapshot,
                dish_amount, delivery_fee, package_fee, discount_amount, pay_amount, user_coupon_id,
                distance_km, merchant_rate, rider_rate, merchant_income, rider_income, platform_income,
                status, pay_time, accept_time, pickup_time, delivered_time, cancel_reason, cancel_by, created_at)
                VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)""",
             (oid, order_no, uid, mid, rider_id, addr_json, dish_amount, dfee, pkg,
              discount, pay, coupon_row_id, dist, M_RATE, R_RATE, m_inc, r_inc, p_inc,
              status, pay_t, accept_t, pickup_t, deliv_t, cancel_reason, cancel_by, created))

        for d_id, dname, dprice, q in items:
            exec("""INSERT INTO order_item (order_id, dish_id, dish_name, price, quantity)
                    VALUES (%s,%s,%s,%s,%s)""", (oid, d_id, dname, dprice, q))
            exec("UPDATE dish SET monthly_sales = monthly_sales + %s WHERE id = %s", (q, d_id))

        # 状态日志（初始迁移一条，有后续状态再补一条到终态）
        chain = {"PENDING_PAYMENT": [("PENDING_PAYMENT", "PENDING_PAYMENT")],
                 "PAID": [("PENDING_PAYMENT", "PAID")],
                 "ACCEPTED": [("PENDING_PAYMENT", "PAID"), ("PAID", "ACCEPTED")],
                 "WAITING_PICKUP": [("PENDING_PAYMENT", "PAID"), ("ACCEPTED", "WAITING_PICKUP")],
                 "DELIVERING": [("PENDING_PAYMENT", "PAID"), ("ACCEPTED", "WAITING_PICKUP"), ("WAITING_PICKUP", "DELIVERING")],
                 "DELIVERED": [("PENDING_PAYMENT", "PAID"), ("WAITING_PICKUP", "DELIVERING"), ("DELIVERING", "DELIVERED")],
                 "CANCELLED": [("PENDING_PAYMENT", "CANCELLED")],
                 "REFUNDED": [("PENDING_PAYMENT", "PAID"), ("PAID", "REFUNDED")]}[status]
        for i, (fr, to) in enumerate(chain):
            exec("""INSERT INTO order_status_log (order_id, from_status, to_status, operator, created_at)
                    VALUES (%s,%s,%s,%s,%s)""",
                 (oid, fr, to, "SYSTEM" if i == 0 else status.lower(), ago(max(1, age - 2 - i * 3))))

        # 用券核销
        if coupon_row_id:
            exec("UPDATE user_coupon SET status=1, used_at=%s, order_id=%s WHERE id=%s",
                 (pay_t, oid, coupon_row_id))

        # 配送中订单：生成商家→目的地插值轨迹（越新越接近目的地）
        if status == "DELIVERING":
            steps = 5
            for k in range(steps):
                t = (k + 1) / steps
                exec("""INSERT INTO rider_location (rider_id, order_id, lng, lat, created_at) VALUES (%s,%s,%s,%s,%s)""",
                     (rider_id, oid,
                      round(mlng + (ulng - mlng) * t + random.uniform(-0.0004, 0.0004), 6),
                      round(mlat + (ulat - mlat) * t + random.uniform(-0.0004, 0.0004), 6),
                      ago(max(1, age - 12 - k * 2))))

        # 已送达：前 N 单带评价 + 商家回复 + 好评行为
        if status == "DELIVERED" and delivered_reviews < 4:
            rating_, content, score = REVIEW_TEXTS[delivered_reviews]
            exec("""INSERT INTO review (order_id, user_id, merchant_id, rating, content, sentiment,
                    sentiment_score, reply, created_at) VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s)""",
                 (oid, uid, mid, rating_, content,
                  "POSITIVE" if rating_ >= 4 else "NEUTRAL", score,
                  "感谢您的认可，欢迎再次光临！" if rating_ >= 4 else "抱歉给您带来不便，我们会尽快改进",
                  ago(max(1, age - 40))))
            delivered_reviews += 1

        orders_meta.append((oid, order_no, status, uid, mid))
        oid += 1

    # ---------- 7. 行为数据 + 收藏（喂推荐系统） ----------
    acts = ["VIEW", "SEARCH", "ADD_CART", "ORDER", "FAVOR"]
    for uid, _p, _n, _lng, _lat, _d, _i in USERS:
        for _ in range(40):
            m = MERCHANTS[random.randint(0, 5)][0]
            dl = dish_id_map[m]
            exec("""INSERT INTO user_behavior (user_id, merchant_id, dish_id, action, created_at)
                    VALUES (%s,%s,%s,%s,%s)""",
                 (uid, m, random.choice(dl), random.choice(acts),
                  ago(random.randint(10, 4000))))
        for m in random.sample([mm[0] for mm in MERCHANTS], 2):
            exec("INSERT INTO favorite (user_id, merchant_id) VALUES (%s,%s)", (uid, m))

    conn.commit()

    # ---------- 8. Redis 库存预热（dish:stock:{id}，Redis 在 docker 容器内） ----------
    import subprocess
    exec("SELECT id, stock FROM dish WHERE merchant_id BETWEEN 2003 AND 2008")
    rows = cur.fetchall()
    ok = 0
    for d_id, stock in rows:
        try:
            r = subprocess.run(
                ["docker", "exec", "waimai-redis", "redis-cli", "SET", f"dish:stock:{d_id}", str(stock)],
                capture_output=True, timeout=10)
            if r.returncode == 0:
                ok += 1
        except Exception as e:
            print(f"[warn] Redis 预热失败 dish:{d_id} → {e}（下单时会自动从 DB 懒加载，不影响使用）")
            break
    if ok:
        print(f"Redis 库存预热完成：{ok} 个菜品")

    print("=" * 60)
    print("生成完成！数据统计：")
    for label, sql in [("商家", "SELECT COUNT(*) FROM merchant WHERE id BETWEEN 2003 AND 2008"),
                       ("菜品", "SELECT COUNT(*) FROM dish WHERE merchant_id BETWEEN 2003 AND 2008"),
                       ("用户", "SELECT COUNT(*) FROM user WHERE id BETWEEN 2101 AND 2104"),
                       ("骑手", "SELECT COUNT(*) FROM rider WHERE id BETWEEN 2111 AND 2113"),
                       ("订单", "SELECT COUNT(*) FROM orders WHERE order_no LIKE 'HZ%'"),
                       ("评价", "SELECT COUNT(*) FROM review WHERE user_id BETWEEN 2101 AND 2104"),
                       ("行为", "SELECT COUNT(*) FROM user_behavior WHERE user_id BETWEEN 2101 AND 2104")]:
        exec(sql)
        print(f"  {label}: {cur.fetchone()[0]}")
    conn.close()
    print("\n订单状态分布：")
    for o in orders_meta:
        print(f"  #{o[0]} {o[1]} [{o[2]}]")

if __name__ == "__main__":
    main()
