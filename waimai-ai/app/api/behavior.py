"""
POST /ai/behavior/feedback  — 推荐行为反馈（点击/下单/收藏）
Java 侧在用户点击推荐菜品或下单时调用，实时更新：
  - dish:ctr:{dishId}  累计点击/曝光，用于 CTR 预估
  - user:profile:{userId}  标签权重增量更新
"""
import logging
from fastapi import APIRouter, Depends, Header, HTTPException

from ..config import settings
from ..svc.scheduler import get_redis_client

logger = logging.getLogger(__name__)
router = APIRouter()

ACTION_DELTA = {
    "click": 1.0,
    "order": 3.0,
    "favorite": 2.0,
    "expose": 0.0,   # 曝光只更新分母，不加分子
}


def verify_token(x_internal_token: str = Header(default="")):
    if x_internal_token != settings.internal_token:
        raise HTTPException(status_code=401, detail="invalid internal token")


@router.post("/behavior/feedback")
def behavior_feedback(payload: dict, _: str = Depends(verify_token)):
    """
    payload:
      userId: int
      dishId: int
      action: "click" | "order" | "favorite" | "expose"
      tags: list[str]  # 菜品标签，由后端传入，省去 Python 查 DB
    """
    uid = payload.get("userId")
    did = payload.get("dish_id") or payload.get("dishId")
    action = (payload.get("action") or "").lower()
    tags: list[str] = payload.get("tags") or []

    if not uid or not did or action not in ACTION_DELTA:
        return {"ok": False, "reason": "invalid params"}

    r = get_redis_client()
    pipe = r.pipeline()

    # 1. 更新 CTR 分子/分母
    ctr_key = f"dish:ctr:{did}"
    if action == "expose":
        pipe.hincrbyfloat(ctr_key, "expose", 1)
    else:
        pipe.hincrbyfloat(ctr_key, "click", ACTION_DELTA[action])
        pipe.hincrbyfloat(ctr_key, "expose", 1)
    pipe.expire(ctr_key, 86400 * 7)

    # 2. 实时增量更新用户标签画像（只在有意义行为时更新）
    delta = ACTION_DELTA[action]
    if delta > 0 and uid and tags:
        profile_key = f"user:profile:{uid}"
        for tag in tags[:20]:   # 防止过长
            pipe.hincrbyfloat(profile_key, tag, delta)
        pipe.expire(profile_key, 86400)

    pipe.execute()
    return {"ok": True}


@router.get("/behavior/ctr/{dish_id}")
def get_ctr(dish_id: int, _: str = Depends(verify_token)):
    """查询单个菜品的 CTR，供管理端推荐效果监控使用。"""
    r = get_redis_client()
    data = r.hgetall(f"dish:ctr:{dish_id}")
    clicks = float(data.get("click") or 0)
    exposes = float(data.get("expose") or 0)
    ctr = round(clicks / exposes, 4) if exposes > 0 else 0.0
    return {"dishId": dish_id, "clicks": clicks, "exposes": exposes, "ctr": ctr}


@router.get("/behavior/stats")
def get_recommend_stats(_: str = Depends(verify_token)):
    """推荐系统整体指标：用于管理端监控仪表板。"""
    r = get_redis_client()
    last_run = r.get("rec:usercf:last_run")
    # 扫描 dish:ctr:* 统计整体 CTR
    total_clicks, total_exposes = 0.0, 0.0
    cursor = 0
    sampled = 0
    while True:
        cursor, keys = r.scan(cursor, match="dish:ctr:*", count=200)
        for key in keys:
            d = r.hgetall(key)
            total_clicks += float(d.get("click") or 0)
            total_exposes += float(d.get("expose") or 0)
            sampled += 1
        if cursor == 0 or sampled >= 2000:
            break
    overall_ctr = round(total_clicks / total_exposes, 4) if total_exposes > 0 else 0.0
    return {
        "usercf_last_run": last_run,
        "sampled_dishes": sampled,
        "total_clicks": total_clicks,
        "total_exposes": total_exposes,
        "overall_ctr": overall_ctr,
    }
