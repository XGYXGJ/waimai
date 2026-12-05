#!/usr/bin/env python3
"""
本地素材批量镜像同步至阿里云 OSS 工具（零外部依赖，纯 Python 标准库）

功能：
1. 自动从项目根目录 .env 读取 OSS_ENDPOINT / OSS_BUCKET / OSS_PREFIX / OSS_ACCESS_KEY_ID / OSS_ACCESS_KEY_SECRET；
2. 递归扫描 uploads/ 下全部本地素材文件，保留本地原件作为兜底副本；
3. 幂等同步（先 HEAD 探测，已存在自动跳过，传 --overwrite 强制覆盖），上传至 {OSS_PREFIX}{relative_path}；
4. 同步完成后随机抽样执行公网 GET 校验，确认线上外链返回 HTTP 200。
"""

import base64
import email.utils
import hashlib
import hmac
import mimetypes
import os
import pathlib
import sys
import urllib.error
import urllib.parse
import urllib.request


ROOT = pathlib.Path(__file__).resolve().parent.parent


def load_env() -> dict[str, str]:
    env = dict(os.environ)
    env_file = ROOT / ".env"
    if env_file.exists():
        for raw in env_file.read_text(encoding="utf-8").splitlines():
            line = raw.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            env.setdefault(k.strip(), v.strip())
    return env


def oss_sign(method: str, content_type: str, date_str: str, bucket: str, full_key: str, ak: str, sk: str) -> str:
    canonical_resource = f"/{bucket}/{full_key}"
    string_to_sign = f"{method}\n\n{content_type}\n{date_str}\n{canonical_resource}"
    digest = hmac.new(sk.encode("utf-8"), string_to_sign.encode("utf-8"), hashlib.sha1).digest()
    return f"OSS {ak}:{base64.b64encode(digest).decode('ascii')}"


def encode_key(key: str) -> str:
    return "/".join(urllib.parse.quote(seg, safe="") for seg in key.split("/"))


def oss_request(method: str, endpoint: str, bucket: str, full_key: str, ak: str, sk: str,
                body: bytes | None = None, content_type: str = "") -> tuple[int, str]:
    ep = endpoint.strip().removeprefix("https://").removeprefix("http://").rstrip("/")
    url = f"https://{bucket}.{ep}/{encode_key(full_key)}"
    date_str = email.utils.formatdate(usegmt=True)
    auth = oss_sign(method, content_type, date_str, bucket, full_key, ak, sk)
    headers = {"Date": date_str, "Authorization": auth}
    if content_type:
        headers["Content-Type"] = content_type
    req = urllib.request.Request(url, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            return resp.status, ""
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", errors="replace")[:200]


def detect_mime(path: pathlib.Path) -> str:
    ext = path.suffix.lower()
    if ext in (".jpg", ".jpeg"):
        return "image/jpeg"
    if ext == ".png":
        return "image/png"
    if ext == ".webp":
        return "image/webp"
    if ext == ".gif":
        return "image/gif"
    mime, _ = mimetypes.guess_type(str(path))
    return mime or "application/octet-stream"


def main():
    overwrite = "--overwrite" in sys.argv
    env = load_env()
    endpoint = env.get("OSS_ENDPOINT", "").strip()
    bucket = env.get("OSS_BUCKET", "").strip()
    prefix = env.get("OSS_PREFIX", "waimai/").strip().lstrip("/")
    if prefix and not prefix.endswith("/"):
        prefix += "/"
    ak = env.get("OSS_ACCESS_KEY_ID", "").strip()
    sk = env.get("OSS_ACCESS_KEY_SECRET", "").strip()
    domain = env.get("OSS_DOMAIN", "").strip().rstrip("/") or f"https://{bucket}.{endpoint}"

    if not all([endpoint, bucket, ak, sk]):
        print("缺少 OSS 配置，请检查 .env 中的 OSS_ENDPOINT / OSS_BUCKET / OSS_ACCESS_KEY_ID / OSS_ACCESS_KEY_SECRET", file=sys.stderr)
        sys.exit(1)

    uploads_dir = ROOT / "uploads"
    if not uploads_dir.exists():
        print(f"本地目录不存在: {uploads_dir}")
        sys.exit(0)

    files = sorted(p for p in uploads_dir.rglob("*") if p.is_file())
    print(f"开始同步本地素材到阿里云 OSS: bucket={bucket}, prefix={prefix}, 本地文件数={len(files)}")

    uploaded = 0
    skipped = 0
    failed = 0
    sample_url = None

    for f in files:
        rel = f.relative_to(uploads_dir).as_posix()
        full_key = prefix + rel
        if not overwrite:
            code, _ = oss_request("HEAD", endpoint, bucket, full_key, ak, sk)
            if code == 200:
                skipped += 1
                sample_url = sample_url or f"{domain}/{encode_key(full_key)}"
                continue
        mime = detect_mime(f)
        code, err = oss_request("PUT", endpoint, bucket, full_key, ak, sk, body=f.read_bytes(), content_type=mime)
        if 200 <= code < 300:
            uploaded += 1
            sample_url = sample_url or f"{domain}/{encode_key(full_key)}"
        else:
            failed += 1
            print(f"  [FAIL] {rel} -> HTTP {code}: {err}")

    print(f"同步完成: total={len(files)}, uploaded={uploaded}, skipped={skipped}, failed={failed}")

    if sample_url:
        try:
            with urllib.request.urlopen(sample_url, timeout=10) as resp:
                size = len(resp.read())
                print(f"公网外链抽样校验: HTTP {resp.status} ({size} bytes) -> {sample_url}")
        except Exception as e:
            print(f"公网外链抽样校验失败: {e} -> {sample_url}", file=sys.stderr)
            sys.exit(1)

    if failed > 0:
        sys.exit(1)


if __name__ == "__main__":
    main()
