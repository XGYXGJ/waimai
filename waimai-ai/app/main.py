"""FastAPI 入口。"""
from contextlib import asynccontextmanager

from fastapi import FastAPI

from .api import admin, chat, recommend, sentiment, forecast, behavior
from .svc.scheduler import start_scheduler, stop_scheduler


@asynccontextmanager
async def lifespan(app: FastAPI):
    start_scheduler()
    yield
    stop_scheduler()


app = FastAPI(title="Waimai AI Service", lifespan=lifespan)

app.include_router(chat.router, prefix="/ai", tags=["chat"])
app.include_router(recommend.router, prefix="/ai", tags=["recommend"])
app.include_router(sentiment.router, prefix="/ai", tags=["sentiment"])
app.include_router(forecast.router, prefix="/ai", tags=["forecast"])
app.include_router(behavior.router, prefix="/ai", tags=["behavior"])
app.include_router(admin.router, prefix="/ai/admin", tags=["admin"])


@app.get("/health")
async def health():
    return {"status": "ok", "service": "waimai-ai", "api": 3}
