#!/usr/bin/env python3
"""
智能外卖平台 — 推荐系统多路召回离线对比实验 + 冷启动验证 + 销量预测回测误差评估
严格对齐本系统 RecommendService / BehaviorStatsService / AiService 的真实算法公式，
直接从本机 MySQL 读取真实数据（user_behavior / orders / dish / merchant / dish_sales_daily），
输出可直接用于毕业论文第 5 章的对照指标表。
"""
import collections
import json
import math
import os
import statistics
import subprocess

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


def query_rows(sql: str):
    cmd = [
        "mysql", "-h", "localhost", "-P", "3306", "-u", "root",
        f"-p{MYSQL_PASS}", "--default-character-set=utf8mb4",
        "-N", "-B", "waimai", "-e", sql,
    ]
    res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8")
    if res.returncode != 0:
        raise RuntimeError(res.stderr.strip())
    rows = []
    for line in res.stdout.splitlines():
        if line.strip():
            rows.append(line.split("\t"))
    return rows


def haversine_km(lng1, lat1, lng2, lat2):
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lng2 - lng1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(min(1.0, math.sqrt(a)))


def parse_tags(raw: str):
    if not raw or raw == "NULL":
        return []
    out = []
    for part in raw.replace("，", ",").split(","):
        t = part.strip()
        if t:
            out.append(t)
    return out


def cosine_sim(a: dict, b: dict):
    dot = sum(v * b[k] for k, v in a.items() if k in b)
    if dot <= 0:
        return 0.0
    na = math.sqrt(sum(v * v for v in a.values()))
    nb = math.sqrt(sum(v * v for v in b.values()))
    return dot / (na * nb) if na > 0 and nb > 0 else 0.0


def eval_recommend():
    # 1. 加载菜品与商家元数据
    merchants = {}
    for r in query_rows(
        "SELECT id, IFNULL(shop_name,''), IFNULL(rating,4.5), IFNULL(lng,0), IFNULL(lat,0), "
        "IFNULL(delivery_radius_km,5.0), IFNULL(open_status,1) FROM merchant"
    ):
        merchants[int(r[0])] = {
            "id": int(r[0]), "name": r[1], "rating": float(r[2]),
            "lng": float(r[3]), "lat": float(r[4]),
            "radius": float(r[5]) if float(r[5]) > 0 else 5.0,
            "open": int(r[6]),
        }

    dishes = {}
    for r in query_rows(
        "SELECT id, merchant_id, IFNULL(name,''), IFNULL(monthly_sales,0), IFNULL(tags,''), IFNULL(status,1) FROM dish WHERE status=1"
    ):
        did = int(r[0])
        mid = int(r[1])
        dishes[did] = {
            "id": did, "merchant_id": mid, "name": r[2],
            "sales": int(r[3]), "tags": parse_tags(r[4]),
            "rating": merchants.get(mid, {}).get("rating", 4.5),
        }

    # 用户默认地址坐标（用于 GEO 路）
    user_loc = {}
    for r in query_rows("SELECT user_id, lng, lat FROM address WHERE lng IS NOT NULL AND lat IS NOT NULL ORDER BY is_default DESC, id ASC"):
        uid = int(r[0])
        if uid not in user_loc:
            user_loc[uid] = (float(r[1]), float(r[2]))

    # 2. 加载真实行为流水（按时间升序）
    ACTION_W = {"ORDER": 3.0, "FAVORITE": 2.0, "FAV": 2.0, "CART": 1.5, "CLICK": 1.0, "VIEW": 0.5}
    user_events = collections.defaultdict(list)
    for r in query_rows(
        "SELECT user_id, dish_id, UPPER(IFNULL(action,'VIEW')), created_at "
        "FROM user_behavior WHERE dish_id IS NOT NULL ORDER BY created_at ASC, id ASC"
    ):
        uid, did = int(r[0]), int(r[1])
        if did not in dishes:
            continue
        user_events[uid].append((did, ACTION_W.get(r[2], 0.5), r[3]))

    # 按时间留出法（每个行为去重菜品数 >= 4 的用户，按时间前 75% 训练，后 25% 至少 1~2 道作测试真值）
    train_matrix = collections.defaultdict(dict)
    test_truth = {}
    for uid, evs in user_events.items():
        # 按首次出现顺序去重，保留时间先后关系
        ordered_unique = []
        seen = set()
        weights = {}
        for did, w, ts in evs:
            weights[did] = max(weights.get(did, 0.0), w)
            if did not in seen:
                seen.add(did)
                ordered_unique.append(did)
        if len(ordered_unique) >= 4:
            split = max(2, int(len(ordered_unique) * 0.7))
            tr_ids = ordered_unique[:split]
            te_ids = ordered_unique[split:]
            for d in tr_ids:
                train_matrix[uid][d] = weights[d]
            test_truth[uid] = set(te_ids)
        else:
            for d in ordered_unique:
                train_matrix[uid][d] = weights[d]

    # 计算训练集菜品流行度（用于 HOT 基线与 ItemCF 归一化）
    train_pop = collections.Counter()
    for uid, dm in train_matrix.items():
        for did in dm:
            train_pop[did] += 1

    # 预计算 ItemCF 共现相似度（与 BehaviorStatsService.computeItemSimilarityBatch 一致）
    cooccur = collections.defaultdict(lambda: collections.Counter())
    for uid, dm in train_matrix.items():
        dlist = list(dm.keys())
        for i in range(len(dlist)):
            for j in range(i + 1, len(dlist)):
                a, b = dlist[i], dlist[j]
                cooccur[a][b] += 1
                cooccur[b][a] += 1
    item_sim = {}
    for a, nbrs in cooccur.items():
        sims = []
        for b, cnt in nbrs.items():
            s = cnt / math.sqrt(max(train_pop[a], 1) * max(train_pop[b], 1))
            sims.append((b, s))
        sims.sort(key=lambda x: x[1], reverse=True)
        item_sim[a] = sims[:30]

    # 预计算 UserCF Top-K 邻居（与 BehaviorStatsService.runUserCfBatch 一致）
    all_uids = list(train_matrix.keys())
    user_cf_scores = {}
    for uid in all_uids:
        vec_a = train_matrix[uid]
        nbrs = []
        for other in all_uids:
            if other == uid:
                continue
            sim = cosine_sim(vec_a, train_matrix[other])
            if sim > 0:
                nbrs.append((other, sim))
        nbrs.sort(key=lambda x: x[1], reverse=True)
        scores = collections.defaultdict(float)
        for other, sim in nbrs[:20]:
            for did, w in train_matrix[other].items():
                if did not in vec_a:
                    scores[did] += sim * w
        user_cf_scores[uid] = dict(scores)

    # 预计算用户标签画像
    user_profiles = {}
    for uid, dm in train_matrix.items():
        tw = collections.defaultdict(float)
        for did, w in dm.items():
            for t in dishes[did]["tags"]:
                tw[t] += w
        if tw:
            mx = max(tw.values())
            user_profiles[uid] = {t: v / mx for t, v in tw.items()}
        else:
            user_profiles[uid] = {}

    # 辅助：附近商家
    def nearby_merchants(uid):
        if uid not in user_loc:
            return set(merchants.keys())
        ulng, ulat = user_loc[uid]
        near = set()
        for mid, m in merchants.items():
            if m["open"] != 1:
                continue
            if m["lng"] == 0 and m["lat"] == 0:
                near.add(mid)
            elif haversine_km(ulng, ulat, m["lng"], m["lat"]) <= m["radius"]:
                near.add(mid)
        return near or set(merchants.keys())

    # 多样性重排（同商家最多 2 个，与 RecommendService.rerank 一致）
    def rerank(ranked_ids, k=10):
        out = []
        mcnt = collections.Counter()
        for did in ranked_ids:
            mid = dishes[did]["merchant_id"]
            if mcnt[mid] >= 2:
                continue
            out.append(did)
            mcnt[mid] += 1
            if len(out) >= k:
                break
        return out

    # 五种策略生成 Top-K 推荐（剔除训练集已交互过的菜品）
    max_sales = max((d["sales"] for d in dishes.values()), default=1) or 1

    def rec_hot(uid, k=10):
        seen = set(train_matrix[uid].keys())
        near = nearby_merchants(uid)
        cands = [d["id"] for d in dishes.values() if d["id"] not in seen and d["merchant_id"] in near]
        cands.sort(key=lambda did: (dishes[did]["sales"], dishes[did]["rating"]), reverse=True)
        return rerank(cands, k)

    def rec_itemcf(uid, k=10):
        seen = set(train_matrix[uid].keys())
        scores = collections.defaultdict(float)
        for seed, w in train_matrix[uid].items():
            for did, sim in item_sim.get(seed, []):
                if did not in seen and did in dishes:
                    scores[did] += sim * w
        ranked = [did for did, _ in sorted(scores.items(), key=lambda x: x[1], reverse=True)]
        return rerank(ranked, k)

    def rec_usercf(uid, k=10):
        scores = user_cf_scores.get(uid, {})
        ranked = [did for did, _ in sorted(scores.items(), key=lambda x: x[1], reverse=True) if did in dishes]
        return rerank(ranked, k)

    def rec_tag_geo(uid, k=10):
        seen = set(train_matrix[uid].keys())
        near = nearby_merchants(uid)
        prof = user_profiles.get(uid, {})
        scores = {}
        for did, d in dishes.items():
            if did in seen:
                continue
            tag_s = sum(prof.get(t, 0.0) for t in d["tags"])
            geo_s = 0.5 if d["merchant_id"] in near else 0.0
            if tag_s > 0 or geo_s > 0:
                scores[did] = tag_s + geo_s + 0.2 * (d["sales"] / max_sales)
        ranked = [did for did, _ in sorted(scores.items(), key=lambda x: x[1], reverse=True)]
        return rerank(ranked, k)

    def rec_fusion(uid, k=10):
        seen = set(train_matrix[uid].keys())
        near = nearby_merchants(uid)
        prof = user_profiles.get(uid, {})

        # 多路召回
        pool = {}  # did -> (best_source, norm_score)
        SOURCE_W = {"USERCF": 0.45, "ITEMCF": 0.40, "TAG": 0.25, "HOT": 0.15, "GEO": 0.10}

        def put(did, src, score):
            if did in seen or did not in dishes:
                return
            if did not in pool:
                pool[did] = [src, score]
            else:
                if SOURCE_W[src] > SOURCE_W[pool[did][0]]:
                    pool[did][0] = src
                pool[did][1] = max(pool[did][1], score)

        # HOT & GEO
        hot_ids = sorted([d["id"] for d in dishes.values() if d["merchant_id"] in near],
                         key=lambda x: dishes[x]["sales"], reverse=True)[:20]
        for did in hot_ids:
            put(did, "HOT", 1.0)
            put(did, "GEO", 1.0)
        # ITEMCF
        icf_raw = collections.defaultdict(float)
        for seed, w in train_matrix[uid].items():
            for did, sim in item_sim.get(seed, []):
                if did not in seen and did in dishes:
                    icf_raw[did] += sim * w
        if icf_raw:
            mx = max(icf_raw.values()) or 1.0
            for did, s in icf_raw.items():
                put(did, "ITEMCF", s / mx)
        # USERCF
        ucf_raw = user_cf_scores.get(uid, {})
        if ucf_raw:
            mx = max(ucf_raw.values()) or 1.0
            for did, s in ucf_raw.items():
                put(did, "USERCF", s / mx)
        # TAG
        if prof:
            tag_raw = {}
            for did, d in dishes.items():
                if did in seen:
                    continue
                s = sum(prof.get(t, 0.0) for t in d["tags"])
                if s > 0:
                    tag_raw[did] = s
            if tag_raw:
                mx = max(tag_raw.values()) or 1.0
                for did, s in tag_raw.items():
                    put(did, "TAG", s / mx)

        # 融合精排（wRec=0.4, wQuality=0.3, wGeo/Tag bonus）
        final_scores = []
        for did, (src, norm_s) in pool.items():
            d = dishes[did]
            rec_s = norm_s * SOURCE_W[src]
            qual_s = 0.5 * (d["sales"] / max_sales) + 0.5 * (d["rating"] / 5.0)
            in_range = 1.0 if d["merchant_id"] in near else 0.0
            total = 0.45 * rec_s + 0.30 * qual_s + 0.25 * in_range
            final_scores.append((did, total))
        final_scores.sort(key=lambda x: x[1], reverse=True)
        return rerank([did for did, _ in final_scores], k)

    strategies = [
        ("HOT (热门基线)", rec_hot),
        ("ItemCF (物品协同过滤)", rec_itemcf),
        ("UserCF (用户协同过滤)", rec_usercf),
        ("Tag + Geo (画像+地理)", rec_tag_geo),
        ("多路召回 + 融合精排 (本系统)", rec_fusion),
    ]

    K = 10
    comparison = []
    eval_users = list(test_truth.keys())
    for name, fn in strategies:
        precs, recs, ndcgs, hits = [], [], [], []
        covered = set()
        for uid in eval_users:
            truth = test_truth[uid]
            pred = fn(uid, K)
            covered.update(pred)
            hit_count = sum(1 for d in pred if d in truth)
            precs.append(hit_count / K)
            recs.append(hit_count / len(truth))
            hits.append(1.0 if hit_count > 0 else 0.0)
            # NDCG@K
            dcg = sum(1.0 / math.log2(idx + 2) for idx, d in enumerate(pred) if d in truth)
            idcg = sum(1.0 / math.log2(idx + 2) for idx in range(min(len(truth), K)))
            ndcgs.append(dcg / idcg if idcg > 0 else 0.0)

        comparison.append({
            "strategy": name,
            "eval_users": len(eval_users),
            "precision_at_10": round(statistics.mean(precs) * 100, 2) if precs else 0.0,
            "recall_at_10": round(statistics.mean(recs) * 100, 2) if recs else 0.0,
            "ndcg_at_10": round(statistics.mean(ndcgs) * 100, 2) if ndcgs else 0.0,
            "hit_rate_at_10": round(statistics.mean(hits) * 100, 2) if hits else 0.0,
            "coverage_pct": round((len(covered) / len(dishes)) * 100, 2) if dishes else 0.0,
        })

    # 3. 新用户冷启动实验（0 历史行为，模拟 6 组常见口味标签 + 广州海珠坐标）
    all_tags = collections.Counter()
    for d in dishes.values():
        for t in d["tags"]:
            all_tags[t] += 1
    top_tags = [t for t, _ in all_tags.most_common(6)]
    cold_cases = [(top_tags[i], top_tags[(i + 1) % len(top_tags)]) for i in range(min(6, len(top_tags)))]
    haizhu_lng, haizhu_lat = 113.3195, 23.0975
    near_hz = {
        mid for mid, m in merchants.items()
        if m["open"] == 1 and (m["lng"] == 0 or haversine_km(haizhu_lng, haizhu_lat, m["lng"], m["lat"]) <= m["radius"])
    }

    hot_tag_hits, cold_tag_hits, hot_in_range, cold_in_range = [], [], [], []
    for t1, t2 in cold_cases:
        prefs = {t1, t2}
        # HOT 基线（不考虑偏好）
        hot_top6 = sorted(dishes.values(), key=lambda d: d["sales"], reverse=True)[:6]
        hot_tag_hits.append(sum(1 for d in hot_top6 if prefs.intersection(d["tags"])) / 6.0)
        hot_in_range.append(sum(1 for d in hot_top6 if d["merchant_id"] in near_hz) / 6.0)
        # 冷启动 TAG+GEO 方案
        scored = []
        for d in dishes.values():
            tm = len(prefs.intersection(d["tags"]))
            in_r = 1.0 if d["merchant_id"] in near_hz else 0.0
            scored.append((d, 0.55 * (1.0 if tm > 0 else 0.0) + 0.30 * in_r + 0.15 * (d["sales"] / max_sales)))
        scored.sort(key=lambda x: x[1], reverse=True)
        cold_top6 = [d for d, _ in scored[:6]]
        cold_tag_hits.append(sum(1 for d in cold_top6 if prefs.intersection(d["tags"])) / 6.0)
        cold_in_range.append(sum(1 for d in cold_top6 if d["merchant_id"] in near_hz) / 6.0)

    cold_start = {
        "simulated_profiles": len(cold_cases),
        "sample_tags": top_tags,
        "hot_baseline_tag_match_pct": round(statistics.mean(hot_tag_hits) * 100, 2) if hot_tag_hits else 0.0,
        "cold_start_tag_match_pct": round(statistics.mean(cold_tag_hits) * 100, 2) if cold_tag_hits else 0.0,
        "hot_baseline_in_range_pct": round(statistics.mean(hot_in_range) * 100, 2) if hot_in_range else 0.0,
        "cold_start_in_range_pct": round(statistics.mean(cold_in_range) * 100, 2) if cold_in_range else 0.0,
    }

    return {
        "dataset": {
            "active_dishes": len(dishes),
            "merchants": len(merchants),
            "users_with_behavior": len(user_events),
            "evaluated_users": len(eval_users),
        },
        "offline_comparison": comparison,
        "cold_start_eval": cold_start,
    }


def simple_forecast_legacy(hist_qtys):
    """旧版预测：近 7 天均值 × 趋势（clamp 0.8~1.2）"""
    if not hist_qtys:
        return 0
    if len(hist_qtys) < 7:
        return round(sum(hist_qtys) / len(hist_qtys))
    base = sum(hist_qtys[-7:]) / 7.0
    prev = sum(hist_qtys[-14:-7]) / 7.0 if len(hist_qtys) >= 14 else base
    trend = 1.0 if prev == 0 else max(0.8, min(1.2, base / prev))
    return round(base * trend)


def holt_damped_forecast(hist_qtys, alpha=0.6, beta=0.4, phi=0.8):
    """优化后预测（与 AiService.simpleForecast 一致）：Holt 阻尼双指数平滑"""
    if not hist_qtys:
        return 0
    if len(hist_qtys) == 1:
        return max(0, hist_qtys[0])
    level = float(hist_qtys[0])
    trend = float(hist_qtys[1] - hist_qtys[0])
    for y in hist_qtys[1:]:
        prev_level = level
        level = alpha * y + (1.0 - alpha) * (level + phi * trend)
        trend = beta * (level - prev_level) + (1.0 - beta) * phi * trend
    return max(0, round(level + phi * trend))


def eval_forecast():
    dish_names = {int(r[0]): r[1] for r in query_rows("SELECT id, name FROM dish")}
    series = collections.defaultdict(list)
    for r in query_rows("SELECT dish_id, stat_date, quantity FROM dish_sales_daily ORDER BY dish_id ASC, stat_date ASC"):
        series[int(r[0])].append((r[1], int(r[2])))

    abs_err_legacy, sq_err_legacy, ape_legacy = [], [], []
    abs_err_holt, sq_err_holt, ape_holt = [], [], []
    abs_err_naive, sq_err_naive, ape_naive = [], [], []
    dish_details = []

    for did, pts in series.items():
        if len(pts) < 15:
            continue
        qtys = [q for _, q in pts]
        d_ae_h, d_ape_h = [], []
        start_idx = max(14, len(qtys) - 7)
        for idx in range(start_idx, len(qtys)):
            hist = qtys[:idx]
            actual = qtys[idx]
            pred_l = simple_forecast_legacy(hist)
            pred_h = holt_damped_forecast(hist)
            pred_n = hist[-1]

            ae_l = abs(pred_l - actual)
            ae_h = abs(pred_h - actual)
            ae_n = abs(pred_n - actual)
            abs_err_legacy.append(ae_l); sq_err_legacy.append(ae_l ** 2)
            abs_err_holt.append(ae_h);   sq_err_holt.append(ae_h ** 2)
            abs_err_naive.append(ae_n);  sq_err_naive.append(ae_n ** 2)
            d_ae_h.append(ae_h)
            if actual > 0:
                ape_legacy.append(ae_l / actual * 100.0)
                ape_h_val = ae_h / actual * 100.0
                ape_holt.append(ape_h_val)
                ape_naive.append(ae_n / actual * 100.0)
                d_ape_h.append(ape_h_val)

        dish_details.append({
            "dishId": did,
            "dishName": dish_names.get(did, f"菜品#{did}"),
            "days_evaluated": len(d_ae_h),
            "avg_actual": round(statistics.mean(qtys[start_idx:]), 2),
            "mae": round(statistics.mean(d_ae_h), 2),
            "mape_pct": round(statistics.mean(d_ape_h), 2) if d_ape_h else 0.0,
        })

    dish_details.sort(key=lambda x: x["avg_actual"], reverse=True)
    return {
        "total_series_dishes": len(dish_details),
        "total_backtest_points": len(abs_err_holt),
        "legacy_7d_ma_trend": {
            "mae": round(statistics.mean(abs_err_legacy), 2) if abs_err_legacy else 0.0,
            "rmse": round(math.sqrt(statistics.mean(sq_err_legacy)), 2) if sq_err_legacy else 0.0,
            "mape_pct": round(statistics.mean(ape_legacy), 2) if ape_legacy else 0.0,
        },
        "naive_yesterday_baseline": {
            "mae": round(statistics.mean(abs_err_naive), 2) if abs_err_naive else 0.0,
            "rmse": round(math.sqrt(statistics.mean(sq_err_naive)), 2) if sq_err_naive else 0.0,
            "mape_pct": round(statistics.mean(ape_naive), 2) if ape_naive else 0.0,
        },
        "holt_damped_optimized": {
            "mae": round(statistics.mean(abs_err_holt), 2) if abs_err_holt else 0.0,
            "rmse": round(math.sqrt(statistics.mean(sq_err_holt)), 2) if sq_err_holt else 0.0,
            "mape_pct": round(statistics.mean(ape_holt), 2) if ape_holt else 0.0,
        },
        "sample_dishes": dish_details[:8],
    }


def main():
    load_env()
    out = {
        "recommend_experiment": eval_recommend(),
        "forecast_backtest": eval_forecast(),
    }
    out_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "offline_eval_result.json")
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=2)
    print(json.dumps(out, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
