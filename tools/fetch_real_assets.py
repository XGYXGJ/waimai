#!/usr/bin/env python3
"""
高清真实美食摄影素材抓取与精修脚本：
- 保留已成功抓取的 Wikimedia Commons 高清素材；
- 针对中文特色菜品/店铺，通过 cn.bing.com 中文美食检索 + 水印图库域名过滤，
  精准补齐剩余及需优化的素材，并用 Pillow 统一裁切尺寸与增色优化后落盘 uploads/demo/。

用法：
  python tools/fetch_real_assets.py --missing
  python tools/fetch_real_assets.py --only dish-3002,dish-1010
"""

from __future__ import annotations

import concurrent.futures
import io
import json
import pathlib
import re
import sys
import urllib.parse
import urllib.request
from PIL import Image, ImageEnhance, ImageOps

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "uploads" / "demo"
OUT_DIR.mkdir(parents=True, exist_ok=True)
MANIFEST_PATH = ROOT / "tools" / "asset_manifest.json"

UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

# 跳过带明显水印或防盗链的商业图库域名
WATERMARK_HOST_RE = re.compile(
    r"(nipic|nximg|ntimg|redocn|taopic|bpic|588ku|51miz|58pic|699pic|ibaotu|tukuppt|ooopic|huitu|vcg\.com|veer\.com|quanjing|hellorf|shutterstock|istockphoto|gettyimages|alamy|dreamstime|123rf|depositphotos|vecteezy|stock\.adobe|rf123|photophoto|tuke88|90sheji|51yuansu|sucai|zcool|kuaiyuntu)",
    re.IGNORECASE,
)

# 每个素材的中文精准美食检索词 + 目标分辨率
CN_SPECS: dict[str, tuple[tuple[int, int], list[str]]] = {
    # 11 家店铺封面 (960x420) & Logo (400x400)
    "shop-1-cover.jpg": ((960, 420), ["家常菜 中餐 美食桌拍", "红烧肉盖饭 中式快餐"]),
    "shop-1-logo.jpg": ((400, 400), ["红烧肉 碗装 美食特写", "秘制红烧肉 美食摄影"]),
    "shop-1001-cover.jpg": ((960, 420), ["川菜 麻辣美食 一桌菜", "水煮牛肉 麻婆豆腐 川菜"]),
    "shop-1001-logo.jpg": ((400, 400), ["川菜 水煮牛肉 麻辣特写", "麻婆豆腐 川菜实拍"]),
    "shop-1002-cover.jpg": ((960, 420), ["奶茶饮品 多杯 美食摄影", "网红奶茶 水果茶 实拍"]),
    "shop-1002-logo.jpg": ((400, 400), ["珍珠奶茶 芋泥波波奶茶 实拍", "高颜值奶茶 单杯特写"]),
    "shop-1003-cover.jpg": ((960, 420), ["日料寿司 刺身拼盘 美食摄影", "三文鱼寿司拼盘 实拍"]),
    "shop-1003-logo.jpg": ((400, 400), ["三文鱼寿司 握寿司 特写", "日式寿司 美食特写"]),
    "shop-1004-cover.jpg": ((960, 420), ["炸鸡汉堡薯条 套餐 美食摄影", "美式炸鸡汉堡 实拍"]),
    "shop-1004-logo.jpg": ((400, 400), ["金黄酥脆炸鸡腿 美食特写", "韩式炸鸡 实拍"]),
    "shop-2003-cover.jpg": ((960, 420), ["广式烧腊 烧鹅叉烧拼盘 美食", "港式烧腊饭 烧鹅 实拍"]),
    "shop-2003-logo.jpg": ((400, 400), ["广式脆皮烧鹅 美食特写", "蜜汁叉烧 港式烧腊"]),
    "shop-2004-cover.jpg": ((960, 420), ["湘菜 湖南小炒 美食一桌", "小炒黄牛肉 农家小炒肉 湘菜"]),
    "shop-2004-logo.jpg": ((400, 400), ["湘菜小炒黄牛肉 美食特写", "农家小炒肉 辣椒炒肉"]),
    "shop-2005-cover.jpg": ((960, 420), ["广式早茶 肠粉 粤式点心", "广东拉肠粉 美食实拍"]),
    "shop-2005-logo.jpg": ((400, 400), ["广式鲜虾肠粉 实拍特写", "广东肠粉 淋酱油"]),
    "shop-2006-cover.jpg": ((960, 420), ["鲜奶茶 水果茶 奶茶店饮品实拍", "手打柠檬茶 鲜奶茶 美食摄影"]),
    "shop-2006-logo.jpg": ((400, 400), ["黑糖珍珠鲜奶 挂壁 实拍", "茉莉奶绿 鲜奶茶"]),
    "shop-2007-cover.jpg": ((960, 420), ["成都冒菜 麻辣烫 一大碗 美食", "四川麻辣冒菜 实拍"]),
    "shop-2007-logo.jpg": ((400, 400), ["成都冒菜 红油 美食特写", "四川麻辣冒菜 碗装"]),
    "shop-2008-cover.jpg": ((960, 420), ["轻食沙拉 牛油果鸡胸肉沙拉 美食", "健康轻食餐 沙拉碗 实拍"]),
    "shop-2008-logo.jpg": ((400, 400), ["鸡胸肉牛油果沙拉 俯拍", "凯撒沙拉 轻食美食"]),
    # 64 道菜品 (640x480)
    "dish-1.jpg": ((640, 480), ["红烧肉饭 盖浇饭 实拍", "招牌红烧肉米饭 下厨房"]),
    "dish-2.jpg": ((640, 480), ["宫保鸡丁饭 盖浇饭 实拍", "宫保鸡丁 美食"]),
    "dish-3.jpg": ((640, 480), ["扬州炒饭 美食实拍", "蛋炒饭 虾仁炒饭"]),
    "dish-4.jpg": ((640, 480), ["番茄鸡蛋面 西红柿鸡蛋面 实拍", "番茄鸡蛋面 美食"]),
    "dish-5.jpg": ((640, 480), ["冰镇酸梅汤 玻璃杯 实拍", "老北京酸梅汤 饮品美食"]),
    "dish-6.jpg": ((640, 480), ["柠檬绿茶 冰柠檬茶 饮品实拍", "手打柠檬绿茶"]),
    "dish-1001.jpg": ((640, 480), ["川菜水煮牛肉 实拍", "水煮牛肉 麻辣"]),
    "dish-1002.jpg": ((640, 480), ["麻婆豆腐 川菜实拍", "麻婆豆腐 美食"]),
    "dish-1003.jpg": ((640, 480), ["川菜回锅肉 实拍", "回锅肉 下厨房"]),
    "dish-1004.jpg": ((640, 480), ["鱼香肉丝 川菜实拍", "鱼香肉丝 美食"]),
    "dish-1005.jpg": ((640, 480), ["四川担担面 实拍", "成都担担面 美食"]),
    "dish-1006.jpg": ((640, 480), ["四川红糖冰粉 冰粉实拍", "成都红糖冰粉 甜品美食"]),
    "dish-1007.jpg": ((640, 480), ["芋泥波波奶茶 芋泥啵啵奶茶 实拍", "紫薯芋泥奶茶 饮品"]),
    "dish-1008.jpg": ((640, 480), ["生椰拿铁 冰咖啡 实拍", "冰生椰拿铁 饮品"]),
    "dish-1009.jpg": ((640, 480), ["杨枝甘露 港式甜品 实拍", "芒果杨枝甘露"]),
    "dish-1010.jpg": ((640, 480), ["满杯百香果 水果茶 实拍", "百香果凤梨茶 冰饮实拍"]),
    "dish-1011.jpg": ((640, 480), ["提拉米苏 甜品蛋糕 实拍", "提拉米苏 美食"]),
    "dish-1012.jpg": ((640, 480), ["葡式蛋挞 芝士蛋挞 实拍", "烤蛋挞 美食"]),
    "dish-1013.jpg": ((640, 480), ["三文鱼刺身 日料实拍", "厚切三文鱼刺身"]),
    "dish-1014.jpg": ((640, 480), ["豪华寿司拼盘 日料实拍", "日式寿司拼盘"]),
    "dish-1015.jpg": ((640, 480), ["金枪鱼握寿司 日料实拍", "金枪鱼寿司"]),
    "dish-1016.jpg": ((640, 480), ["日式鳗鱼饭 蒲烧鳗鱼饭 实拍", "鳗鱼饭 美食"]),
    "dish-1017.jpg": ((640, 480), ["日式味噌汤 实拍", "味增汤 豆腐"]),
    "dish-1018.jpg": ((640, 480), ["日式茶碗蒸 鸡蛋羹 实拍", "茶碗蒸 日料"]),
    "dish-1019.jpg": ((640, 480), ["香辣炸鸡桶 炸鸡 实拍", "酥脆炸鸡翅鸡腿"]),
    "dish-1020.jpg": ((640, 480), ["黄金鸡块 麦乐鸡块 炸鸡块实拍", "上校鸡块 炸鸡块美食"]),
    "dish-1021.jpg": ((640, 480), ["双层牛肉芝士汉堡 实拍", "双层牛肉堡 美食"]),
    "dish-1022.jpg": ((640, 480), ["香辣鸡腿堡 汉堡 实拍", "酥脆鸡腿汉堡"]),
    "dish-1023.jpg": ((640, 480), ["冰可乐 玻璃杯加冰 实拍", "冰镇可乐 饮品"]),
    "dish-1024.jpg": ((640, 480), ["黄金炸薯条 番茄酱 实拍", "美式炸薯条"]),
    "dish-3001.jpg": ((640, 480), ["广式烧鹅饭 烧鹅 实拍", "脆皮烧鹅饭"]),
    "dish-3002.jpg": ((640, 480), ["港式蜜汁叉烧饭 叉烧饭 实拍", "广式叉烧饭 溏心蛋"]),
    "dish-3003.jpg": ((640, 480), ["广式白切鸡饭 白斩鸡 实拍", "白切鸡 姜葱蓉"]),
    "dish-3004.jpg": ((640, 480), ["广式烧鸭 脆皮烤鸭 例牌 实拍", "港式烧鸭"]),
    "dish-3005.jpg": ((640, 480), ["广式豉油皇鸡爪 虎皮凤爪 实拍", "卤水鸡爪 粤菜"]),
    "dish-3006.jpg": ((640, 480), ["广式老火例汤 菜干猪骨汤 实拍", "广东煲汤 猪骨汤 碗装"]),
    "dish-3207.jpg": ((640, 480), ["湘西土匪鸭 湘菜实拍", "湖南红烧辣鸭 干锅鸭 实拍"]),
    "dish-3208.jpg": ((640, 480), ["湘菜小炒黄牛肉 实拍", "辣椒炒黄牛肉"]),
    "dish-3209.jpg": ((640, 480), ["农家小炒肉 辣椒炒肉 湘菜实拍", "湖南小炒肉"]),
    "dish-3210.jpg": ((640, 480), ["紫苏炒田螺 爆炒田螺 实拍", "香辣炒田螺 美食"]),
    "dish-3211.jpg": ((640, 480), ["广式腊味煲仔饭 砂锅煲仔饭 实拍", "腊肠煲仔饭 美食"]),
    "dish-3212.jpg": ((640, 480), ["一碗白米饭 东北大米饭 实拍", "香喷喷白米饭 碗装实拍"]),
    "dish-3413.jpg": ((640, 480), ["广式鲜虾肠粉 虾仁肠粉 实拍", "鲜虾拉肠"]),
    "dish-3414.jpg": ((640, 480), ["广式牛肉肠粉 牛肉拉肠 实拍", "广东牛肉肠粉 美食"]),
    "dish-3415.jpg": ((640, 480), ["鸡蛋瘦肉肠粉 广式拉肠 实拍", "广式鸡蛋肠粉 早餐实拍"]),
    "dish-3416.jpg": ((640, 480), ["广式斋肠粉 混酱肠粉 实拍", "广式布拉肠粉"]),
    "dish-3417.jpg": ((640, 480), ["广式艇仔粥 荔湾艇仔粥 实拍", "广东艇仔粥"]),
    "dish-3418.jpg": ((640, 480), ["广式鲜虾云吞面 港式竹升面 实拍", "云吞面"]),
    "dish-3619.jpg": ((640, 480), ["茉莉奶绿 奶茶杯 实拍", "轻乳茶 茉莉绿茶奶茶"]),
    "dish-3620.jpg": ((640, 480), ["黑糖珍珠鲜奶 烤黑糖波波 实拍", "黑糖波霸鲜奶"]),
    "dish-3621.jpg": ((640, 480), ["冰抹茶拿铁 抹茶奶茶 实拍", "抹茶拿铁"]),
    "dish-3622.jpg": ((640, 480), ["满杯百香果 鲜果茶 实拍", "百香果柠檬果茶 饮品杯"]),
    "dish-3623.jpg": ((640, 480), ["多肉葡萄 芝士葡萄果茶 实拍", "手剥葡萄果茶 奶茶杯"]),
    "dish-3624.jpg": ((640, 480), ["鸭屎香手打柠檬茶 暴打柠檬茶 实拍", "广式手打柠檬茶 饮品杯"]),
    "dish-3825.jpg": ((640, 480), ["四川冒菜 成都冒菜套餐 实拍", "麻辣冒菜 一大碗 美食"]),
    "dish-3826.jpg": ((640, 480), ["麻辣牛肉冒菜 嫩牛肉冒菜 实拍", "成都牛肉冒菜 美食"]),
    "dish-3827.jpg": ((640, 480), ["素菜冒菜 麻辣素冒菜 实拍", "红油素冒菜 四川小吃"]),
    "dish-3828.jpg": ((640, 480), ["手工红糖冰粉 水果冰粉 实拍", "成都冰粉 甜品碗"]),
    "dish-3829.jpg": ((640, 480), ["四川小酥肉 现炸酥肉 实拍", "金黄炸小酥肉 辣椒面"]),
    "dish-4030.jpg": ((640, 480), ["蜂蜜芥末炸鸡 韩式炸鸡 实拍", "蜂蜜芥末酱炸鸡 美食"]),
    "dish-4031.jpg": ((640, 480), ["香辣炸鸡翅 脆皮鸡翅 实拍", "奥尔良烤鸡翅 炸鸡翅"]),
    "dish-4032.jpg": ((640, 480), ["无骨炸鸡块 韩式无骨炸鸡 实拍", "盐酥鸡 无骨炸鸡桶"]),
    "dish-4033.jpg": ((640, 480), ["鸡胸肉牛油果沙拉 轻食沙拉 实拍", "牛油果鸡肉沙拉碗"]),
    "dish-4034.jpg": ((640, 480), ["凯撒沙拉 鸡肉凯撒沙拉 实拍", "经典凯撒沙拉 美食"]),
}


def search_bing_cn(query: str, count: int = 16) -> list[str]:
    q = urllib.parse.quote(query)
    url = f"https://cn.bing.com/images/async?q={q}&first=0&count={count}&mmasync=1"
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "zh-CN,zh;q=0.9"})
    try:
        html = urllib.request.urlopen(req, timeout=10).read().decode("utf-8", "ignore")
    except Exception:
        return []
    raw_urls = re.findall(r'murl&quot;:&quot;(https?://[^&]+?)&quot;', html)
    clean = []
    for u in raw_urls:
        if WATERMARK_HOST_RE.search(u):
            continue
        if u not in clean:
            clean.append(u)
    return clean


def download_and_fit(img_url: str, size: tuple[int, int]) -> bytes | None:
    req = urllib.request.Request(img_url, headers={"User-Agent": UA, "Referer": "https://cn.bing.com/"})
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            ctype = (resp.headers.get("Content-Type") or "").lower()
            if ctype and "image" not in ctype and "octet-stream" not in ctype:
                return None
            raw = resp.read(5 * 1024 * 1024)
        if len(raw) < 8000:
            return None
        im = Image.open(io.BytesIO(raw))
        im = ImageOps.exif_transpose(im)
        w, h = im.size
        if w < 360 or h < 260:
            return None
        ratio = w / max(h, 1)
        if ratio < 0.55 or ratio > 2.8:
            return None
        if im.mode != "RGB":
            im = im.convert("RGB")
        # 过滤低饱和浅蓝白底的防盗链占位图 / 纯白图
        small = im.resize((32, 32))
        hsv_pixels = list(small.convert("HSV").getdata())
        avg_s = sum(p[1] for p in hsv_pixels) / len(hsv_pixels)
        avg_v = sum(p[2] for p in hsv_pixels) / len(hsv_pixels)
        if avg_v > 218 and avg_s < 28:
            return None
        fitted = ImageOps.fit(im, size, method=Image.Resampling.LANCZOS, centering=(0.5, 0.5))
        fitted = ImageEnhance.Color(fitted).enhance(1.06)
        fitted = ImageEnhance.Contrast(fitted).enhance(1.03)
        fitted = ImageEnhance.Sharpness(fitted).enhance(1.06)
        buf = io.BytesIO()
        fitted.save(buf, format="JPEG", quality=86, optimize=True, progressive=True)
        return buf.getvalue()
    except Exception:
        return None


import threading
URL_LOCK = threading.Lock()


def fetch_one(fn: str, size: tuple[int, int], queries: list[str], used_urls: set[str]) -> dict:
    for q in queries:
        for u in search_bing_cn(q, count=20):
            with URL_LOCK:
                if u in used_urls:
                    continue
                used_urls.add(u)
            data = download_and_fit(u, size)
            if data:
                (OUT_DIR / fn).write_bytes(data)
                return {"file": fn, "ok": True, "bytes": len(data), "source": "bing_cn", "query": q, "url": u, "title": q}
    return {"file": fn, "ok": False, "queries": queries}


def main():
    missing_only = "--missing" in sys.argv
    only: set[str] | None = None
    for i, arg in enumerate(sys.argv[1:]):
        if arg == "--only" and i + 2 <= len(sys.argv) - 1:
            only = {x.strip() for x in sys.argv[i + 2].split(",") if x.strip()}
            only = {x if x.endswith(".jpg") else f"{x}.jpg" for x in only}

    manifest: dict[str, dict] = {}
    if MANIFEST_PATH.exists():
        try:
            manifest = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
        except Exception:
            manifest = {}

    tasks: list[tuple[str, tuple[int, int], list[str]]] = []
    for fn, (sz, qs) in CN_SPECS.items():
        if only is not None:
            if fn in only:
                tasks.append((fn, sz, qs))
        elif missing_only:
            cur = manifest.get(fn)
            if not (cur and cur.get("ok") and (OUT_DIR / fn).exists()):
                tasks.append((fn, sz, qs))
        else:
            tasks.append((fn, sz, qs))

    retarget = {t[0] for t in tasks}
    used_urls: set[str] = {v["url"] for k, v in manifest.items() if v.get("ok") and v.get("url") and k not in retarget}

    print(f"本次准备并发抓取 {len(tasks)} 张中文高清美食图 -> {OUT_DIR}")
    ok_count = 0
    fail_list: list[str] = []

    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        future_map = {pool.submit(fetch_one, fn, sz, qs, used_urls): fn for fn, sz, qs in tasks}
        for idx, fut in enumerate(concurrent.futures.as_completed(future_map), 1):
            res = fut.result()
            fn = res["file"]
            manifest[fn] = res
            if res["ok"]:
                ok_count += 1
                used_urls.add(res["url"])
                print(f"[{idx:02d}/{len(tasks)}] OK   {fn:<22s} ({res['bytes']//1024:>3d} KB) [{res['source']}] {res['query']}")
            else:
                fail_list.append(fn)
                print(f"[{idx:02d}/{len(tasks)}] FAIL {fn:<22s}")

    MANIFEST_PATH.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    total_ok = sum(1 for k in CN_SPECS if manifest.get(k, {}).get("ok"))
    print(f"\n完成！本轮成功={ok_count}/{len(tasks)}，失败={len(fail_list)}；总计={total_ok}/{len(CN_SPECS)}")
    if fail_list:
        print("失败列表:", ", ".join(fail_list))
        sys.exit(2)


if __name__ == "__main__":
    main()
