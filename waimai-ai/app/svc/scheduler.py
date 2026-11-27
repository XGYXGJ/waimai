"""
APScheduler 调度器：管理所有定时批量任务。
在 FastAPI lifespan 中启动/停止，不依赖外部 Celery/Worker。
"""
import logging

import pymysql
import pymysql.cursors
import redis as redis_lib
from apscheduler.schedulers.background import BackgroundScheduler

from ..config import settings
from .usercf import run_usercf_batch

logger = logging.getLogger(__name__)

_scheduler: BackgroundScheduler | None = None
_redis_client = None


def _get_redis():
    global _redis_client
    if _redis_client is None:
        _redis_client = redis_lib.Redis(
            host=settings.redis_host,
            port=settings.redis_port,
            password=settings.redis_password or None,
            db=settings.redis_db,
            decode_responses=True,
        )
    return _redis_client


def _db_conn_factory():
    return pymysql.connect(
        host=settings.mysql_host,
        port=settings.mysql_port,
        user=settings.mysql_user,
        password=settings.mysql_password,
        database=settings.mysql_db,
        charset="utf8mb4",
        cursorclass=pymysql.cursors.DictCursor,
        connect_timeout=10,
    )


def _run_usercf():
    summary = run_usercf_batch(_db_conn_factory, _get_redis())
    logger.info("UserCF 调度完成: %s", summary)


def start_scheduler():
    global _scheduler
    if _scheduler is not None:
        return
    _scheduler = BackgroundScheduler(timezone="Asia/Shanghai")
    # 每小时整点运行 UserCF 批量
    _scheduler.add_job(_run_usercf, "cron", minute=0, id="usercf_hourly",
                       max_instances=1, coalesce=True)
    _scheduler.start()
    logger.info("APScheduler 已启动（UserCF 每小时整点运行）")
    # 启动时立即跑一次，预热 Redis 缓存
    try:
        _run_usercf()
    except Exception:
        logger.warning("启动预热 UserCF 失败，等待下次调度", exc_info=True)


def stop_scheduler():
    global _scheduler
    if _scheduler:
        _scheduler.shutdown(wait=False)
        _scheduler = None
        logger.info("APScheduler 已停止")


def get_redis_client():
    return _get_redis()
