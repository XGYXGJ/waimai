"""POST /ai/recommend  — 推荐理由生成（带用户画像、CTR、来源上下文）。"""
import json
import logging

from fastapi import APIRouter, Depends, Header, HTTPException

from ..config import settings
from ..llm.client import get_llm, parse_json, LlmError
from ..llm.prompts import RECOMMEND_SYSTEM
from ..svc.scheduler import get_redis_client

logger = logging.getLogger(__name__)
router = APIRouter()


def verify_token(x_internal_token: str = Header(default="")):
    if x_internal_token != settings.internal_token:
        raise HTTPException(status_code=401, detail="invalid internal token")


@router.post("/recommend")
def recommend(payload: dict, _: str = Depends(verify_token)):
    """
    payload:
      candidates:  [{dishId, dishName, price, source, ctr, tags, merchantName}, ...]
      userProfile: {tag→score}  # 用户画像（可选）
      context:     {time, lat, lng}
      userId:      int（可选，用于读 Redis 画像兜底）
    """
    candidates = payload.get("candidates") or []
    profile    = payload.get("userProfile") or {}
    context    = payload.get("context") or {}
    user_id    = payload.get("userId")

    # 画像为空时，尝试从 Redis 读取（Java 侧也会传，这里做双保险）
    if not profile and user_id:
        try:
            r = get_redis_client()
            profile = r.hgetall(f"user:profile:{user_id}") or {}
        except Exception:
            profile = {}

    # 构造给 LLM 的输入（只传必要字段，节省 token）
    slim_candidates = []
    for c in candidates[:10]:    # 最多10个，避免 prompt 过长
        slim_candidates.append({
            "dishId":      c.get("dishId"),
            "dishName":    c.get("dishName"),
            "source":      c.get("source", "HOT"),
            "ctr":         round(float(c.get("ctr") or 0), 3),
            "tags":        c.get("tags") or [],
            "merchantName": c.get("merchantName", ""),
        })

    # 用户画像只取 top 10 标签（非分类标签）
    top_tags = sorted(
        [(k, float(v)) for k, v in profile.items() if not k.startswith("cat:")],
        key=lambda x: x[1], reverse=True
    )[:10]
    slim_profile = {k: round(v, 2) for k, v in top_tags}

    user_msg = {
        "candidates":  slim_candidates,
        "userProfile": slim_profile,
        "context":     context,
    }
    messages = [
        {"role": "system", "content": RECOMMEND_SYSTEM},
        {"role": "user",   "content": json.dumps(user_msg, ensure_ascii=False)},
    ]
    try:
        raw   = get_llm().chat(messages, json_mode=False, max_tokens=600)
        logger.debug("推荐理由原始返回: %s", raw[:200])
        items = parse_json(raw)
        # 兼容 {"items":[...]}, {"reasons":[...]}, 或直接 [...]
        if isinstance(items, dict):
            items = items.get("items") or items.get("reasons") or items.get("data") or []
        if not isinstance(items, list):
            raise ValueError(f"返回格式不是数组: {type(items)}")
        # 过滤掉缺少必要字段的条目
        items = [i for i in items if isinstance(i, dict) and "dishId" in i and "reason" in i]
        return {"items": items, "degraded": False}
    except LlmError as e:
        logger.warning("推荐理由 LLM 全降级: %s", e)
        return {"items": [], "degraded": True}
    except Exception as e:
        logger.warning("推荐理由解析失败: %s", e)
        return {"items": [], "degraded": True}
