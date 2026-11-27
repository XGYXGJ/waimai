"""
UserCF 批量计算：用户协同过滤。
每小时由 APScheduler 触发，结果写入 Redis，供 Java RecommendService 读取。

Redis key 规范（与 Java 侧约定）：
  user:cf:{userId}        → list<"dishId:score"> top-30，TTL 2h
  user:profile:{userId}   → hash<tag→score>，TTL 24h（行为实时更新）
  dish:ctr:{dishId}       → float，TTL 7d（由行为反馈写入）
  rec:usercf:last_run     → 上次运行时间戳，供健康检查
"""
import json
import logging
import math
import time
from collections import defaultdict
from typing import Optional

logger = logging.getLogger(__name__)

# ------------------------------------------------------------------
# 数据拉取
# ------------------------------------------------------------------

def _fetch_behaviors(conn) -> list[dict]:
    """拉取近 30 天 ORDER/CLICK/FAVORITE 行为，权重不同。"""
    with conn.cursor() as cur:
        cur.execute("""
            SELECT user_id, dish_id, merchant_id, action, created_at
            FROM user_behavior
            WHERE created_at >= DATE_SUB(NOW(), INTERVAL 30 DAY)
              AND dish_id IS NOT NULL
            ORDER BY created_at DESC
            LIMIT 200000
        """)
        return cur.fetchall()


def _fetch_dishes(conn) -> dict[int, dict]:
    """拉取上架菜品基础信息（用于标签更新）。"""
    with conn.cursor() as cur:
        cur.execute("""
            SELECT d.id, d.name, d.tags, d.merchant_id, d.monthly_sales,
                   m.category_id
            FROM dish d
            LEFT JOIN merchant m ON d.merchant_id = m.id
            WHERE d.status = 1
        """)
        rows = cur.fetchall()
    return {r["id"]: r for r in rows}


# ------------------------------------------------------------------
# 核心计算
# ------------------------------------------------------------------

ACTION_WEIGHT = {
    "ORDER": 3.0,
    "FAVORITE": 2.0,
    "CLICK": 1.0,
    "VIEW": 0.5,
}


def _build_user_dish_matrix(behaviors: list[dict]) -> dict[int, dict[int, float]]:
    """
    构建用户-菜品评分矩阵（隐式反馈加权）。
    同一用户对同一菜品多次交互，取最大权重，避免重复累加。
    """
    matrix: dict[int, dict[int, float]] = defaultdict(lambda: defaultdict(float))
    for b in behaviors:
        uid = b["user_id"]
        did = b["dish_id"]
        w = ACTION_WEIGHT.get(b["action"], 0.5)
        if w > matrix[uid][did]:
            matrix[uid][did] = w
    return matrix


def _cosine_sim(vec_a: dict[int, float], vec_b: dict[int, float]) -> float:
    """基于隐式评分的余弦相似度。"""
    common = set(vec_a) & set(vec_b)
    if not common:
        return 0.0
    dot = sum(vec_a[k] * vec_b[k] for k in common)
    norm_a = math.sqrt(sum(v * v for v in vec_a.values()))
    norm_b = math.sqrt(sum(v * v for v in vec_b.values()))
    if norm_a == 0 or norm_b == 0:
        return 0.0
    return dot / (norm_a * norm_b)


def _compute_usercf(
    matrix: dict[int, dict[int, float]],
    top_k_users: int = 20,
    top_n_dishes: int = 30,
) -> dict[int, list[tuple[int, float]]]:
    """
    对每个用户，找 top_k 个最相似用户，聚合其菜品评分作为推荐候选。
    返回 {userId: [(dishId, score), ...]} top_n_dishes。

    规模限制：超过 50000 用户时，只计算活跃用户（近7天有行为）。
    """
    users = list(matrix.keys())
    recs: dict[int, list[tuple[int, float]]] = {}

    for i, uid in enumerate(users):
        sim_users: list[tuple[int, float]] = []
        for j, other in enumerate(users):
            if other == uid:
                continue
            sim = _cosine_sim(matrix[uid], matrix[other])
            if sim > 0:
                sim_users.append((other, sim))
        sim_users.sort(key=lambda x: x[1], reverse=True)
        sim_users = sim_users[:top_k_users]

        # 聚合相似用户的菜品评分，排除目标用户已交互的菜品
        seen = set(matrix[uid].keys())
        scores: dict[int, float] = defaultdict(float)
        for other_uid, sim in sim_users:
            for did, rating in matrix[other_uid].items():
                if did not in seen:
                    scores[did] += sim * rating

        sorted_dishes = sorted(scores.items(), key=lambda x: x[1], reverse=True)
        recs[uid] = sorted_dishes[:top_n_dishes]

    return recs


# ------------------------------------------------------------------
# 用户画像更新（标签权重）
# ------------------------------------------------------------------

def _update_user_profiles(
    matrix: dict[int, dict[int, float]],
    dishes: dict[int, dict],
    redis_client,
) -> None:
    """
    基于交互行为更新 user:profile:{userId} hash。
    标签来源：菜品 tags 字段（逗号分隔）+ 商家分类。
    """
    pipe = redis_client.pipeline()
    ttl = 86400  # 24h

    for uid, dish_scores in matrix.items():
        tag_weights: dict[str, float] = defaultdict(float)
        for did, score in dish_scores.items():
            dish = dishes.get(did)
            if not dish:
                continue
            tags_str = dish.get("tags") or ""
            tags = [t.strip() for t in tags_str.split(",") if t.strip()]
            # 加入商家分类作为粗粒度标签
            if dish.get("category_id"):
                tags.append(f"cat:{dish['category_id']}")
            for tag in tags:
                tag_weights[tag] += score

        if not tag_weights:
            continue

        # 归一化
        max_w = max(tag_weights.values())
        normalized = {t: round(w / max_w, 4) for t, w in tag_weights.items()}
        key = f"user:profile:{uid}"
        pipe.delete(key)
        pipe.hset(key, mapping=normalized)
        pipe.expire(key, ttl)

    pipe.execute()
    logger.info("用户画像更新完成，共 %d 位用户", len(matrix))


# ------------------------------------------------------------------
# 写入 Redis
# ------------------------------------------------------------------

def _write_usercf_to_redis(
    recs: dict[int, list[tuple[int, float]]],
    redis_client,
) -> None:
    pipe = redis_client.pipeline()
    ttl = 7200  # 2h，下次批量计算前有效

    for uid, dishes in recs.items():
        key = f"user:cf:{uid}"
        pipe.delete(key)
        if dishes:
            # 格式: "dishId:score"，与 Java ItemCF 路一致
            vals = [f"{did}:{score:.4f}" for did, score in dishes]
            pipe.rpush(key, *vals)
            pipe.expire(key, ttl)

    pipe.execute()
    logger.info("UserCF 写入 Redis 完成，共 %d 位用户", len(recs))


# ------------------------------------------------------------------
# 主入口
# ------------------------------------------------------------------

def run_usercf_batch(db_conn_factory, redis_client) -> dict:
    """
    对外暴露的批量计算入口，由 APScheduler 每小时调用。
    返回运行摘要供健康检查。
    """
    t0 = time.time()
    summary = {"status": "ok", "users": 0, "error": None}
    try:
        conn = db_conn_factory()
        try:
            behaviors = _fetch_behaviors(conn)
            dishes = _fetch_dishes(conn)
        finally:
            conn.close()

        if not behaviors:
            logger.warning("UserCF: 无行为数据，跳过本次计算")
            summary["status"] = "skipped"
            return summary

        matrix = _build_user_dish_matrix(behaviors)
        recs = _compute_usercf(matrix)
        _write_usercf_to_redis(recs, redis_client)
        _update_user_profiles(matrix, dishes, redis_client)

        redis_client.set("rec:usercf:last_run", int(time.time()), ex=86400)
        summary["users"] = len(recs)
        elapsed = time.time() - t0
        logger.info("UserCF 批量完成：%d 用户，耗时 %.1fs", len(recs), elapsed)
    except Exception as e:
        logger.exception("UserCF 批量计算失败")
        summary["status"] = "error"
        summary["error"] = str(e)

    return summary
