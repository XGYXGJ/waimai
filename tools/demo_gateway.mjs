/**
 * 小饿外卖 · 四端本地聚合网关（纯 Node.js 内置模块，零依赖）
 * - 静态托管四端 build:nginx 产物（/、/rider/、/merchant/、/admin/），带 SPA fallback 与 gzip 压缩
 * - 将 /api/、/uploads/、/swagger-ui、/v3/api-docs 反向代理到本机后端 127.0.0.1:8081
 * - 原生支持 /ws WebSocket 双向透传（公网 HTTPS 访问自动走 wss://）
 */
import http from 'node:http';
import net from 'node:net';
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const PORT = Number(process.env.DEMO_PORT || 8088);
const BACKEND_HOST = process.env.BACKEND_HOST || '127.0.0.1';
const BACKEND_PORT = Number(process.env.BACKEND_PORT || 8081);

const APPS = [
  { prefix: '/rider', dir: path.join(ROOT, 'waimai-web/apps/rider-h5/dist') },
  { prefix: '/merchant', dir: path.join(ROOT, 'waimai-web/apps/merchant-web/dist') },
  { prefix: '/admin', dir: path.join(ROOT, 'waimai-web/apps/admin-web/dist') },
  { prefix: '', dir: path.join(ROOT, 'waimai-web/apps/user-h5/dist') },
];

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.gif': 'image/gif',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
};

const COMPRESSIBLE = new Set(['.html', '.js', '.mjs', '.css', '.json', '.svg']);

function isBackendPath(urlPath) {
  return (
    urlPath.startsWith('/api/') ||
    urlPath === '/api' ||
    urlPath.startsWith('/uploads/') ||
    urlPath.startsWith('/swagger-ui') ||
    urlPath.startsWith('/v3/api-docs')
  );
}

function proxyHttp(req, res) {
  const headers = { ...req.headers };
  headers['x-forwarded-for'] = req.socket.remoteAddress || '127.0.0.1';
  headers['x-forwarded-proto'] = headers['x-forwarded-proto'] || 'https';
  const proxyReq = http.request(
    {
      hostname: BACKEND_HOST,
      port: BACKEND_PORT,
      path: req.url,
      method: req.method,
      headers,
    },
    (proxyRes) => {
      res.writeHead(proxyRes.statusCode || 502, proxyRes.headers);
      proxyRes.pipe(res);
    }
  );
  proxyReq.on('error', (err) => {
    if (!res.headersSent) {
      res.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify({ code: 502, msg: `后端 8081 未启动或不可达: ${err.code || err.message}` }));
    }
  });
  req.pipe(proxyReq);
}

function serveStatic(req, res, urlPath) {
  // 无尾斜杠重定向到带斜杠子路径
  if (urlPath === '/rider' || urlPath === '/merchant' || urlPath === '/admin') {
    res.writeHead(301, { Location: `${urlPath}/` });
    res.end();
    return;
  }

  let matched = APPS[APPS.length - 1];
  let relPath = urlPath;
  for (const app of APPS) {
    if (app.prefix && (urlPath === app.prefix || urlPath.startsWith(app.prefix + '/'))) {
      matched = app;
      relPath = urlPath.slice(app.prefix.length) || '/';
      break;
    }
  }

  const safeRel = path.normalize(decodeURIComponent(relPath)).replace(/^(\.\.[/\\])+/, '');
  let filePath = path.join(matched.dir, safeRel === '/' || safeRel === '\\' ? 'index.html' : safeRel);

  if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
    filePath = path.join(matched.dir, 'index.html');
  }
  if (!fs.existsSync(filePath)) {
    res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end('Frontend dist not found. Please run: npm run build:nginx');
    return;
  }

  const ext = path.extname(filePath).toLowerCase();
  const mime = MIME[ext] || 'application/octet-stream';
  const cacheControl = filePath.endsWith('index.html')
    ? 'no-cache'
    : 'public, max-age=86400';

  const acceptGzip = String(req.headers['accept-encoding'] || '').includes('gzip');
  if (acceptGzip && COMPRESSIBLE.has(ext)) {
    res.writeHead(200, {
      'Content-Type': mime,
      'Content-Encoding': 'gzip',
      'Cache-Control': cacheControl,
      Vary: 'Accept-Encoding',
    });
    fs.createReadStream(filePath).pipe(zlib.createGzip()).pipe(res);
  } else {
    const stat = fs.statSync(filePath);
    res.writeHead(200, {
      'Content-Type': mime,
      'Content-Length': stat.size,
      'Cache-Control': cacheControl,
    });
    fs.createReadStream(filePath).pipe(res);
  }
}

const server = http.createServer((req, res) => {
  const urlPath = (req.url || '/').split('?')[0];
  if (isBackendPath(urlPath)) {
    proxyHttp(req, res);
  } else {
    serveStatic(req, res, urlPath);
  }
});

// WebSocket (/ws) 原始 TCP 升级透传到后端 8081
server.on('upgrade', (req, clientSocket, head) => {
  const upstream = net.connect(BACKEND_PORT, BACKEND_HOST, () => {
    const reqLines = [`${req.method} ${req.url} HTTP/${req.httpVersion}`];
    for (let i = 0; i < req.rawHeaders.length; i += 2) {
      reqLines.push(`${req.rawHeaders[i]}: ${req.rawHeaders[i + 1]}`);
    }
    upstream.write(reqLines.join('\r\n') + '\r\n\r\n');
    if (head && head.length) upstream.write(head);
    upstream.pipe(clientSocket);
    clientSocket.pipe(upstream);
  });
  upstream.on('error', () => clientSocket.destroy());
  clientSocket.on('error', () => upstream.destroy());
});

server.listen(PORT, '127.0.0.1', () => {
  console.log(`[DemoGateway] Ready on http://127.0.0.1:${PORT} -> backend http://${BACKEND_HOST}:${BACKEND_PORT}`);
});
