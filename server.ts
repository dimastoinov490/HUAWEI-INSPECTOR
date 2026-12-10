import express from 'express';
import http from 'node:http';
import https from 'node:https';
import path from 'node:path';
import fs from 'node:fs';
import net from 'node:net';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const IS_PROD = process.env.NODE_ENV === 'production';
const PORT = IS_PROD ? Number(process.env.PORT || 3000) : 3000;

function isAllowedRouterHost(rawHost: string): boolean {
  const host = rawHost.trim().toLowerCase().replace(/^\[|\]$/g, '');
  if (!host) return false;
  if (host === '169.254.169.254' || host === 'metadata.google.internal') {
    return false;
  }
  if (
    host === 'localhost' ||
    host === 'hi.link' ||
    host === 'homerouter.cpe' ||
    host.endsWith('.local') ||
    host.endsWith('.lan')
  ) {
    return true;
  }
  if (net.isIPv4(host)) {
    const parts = host.split('.').map(Number);
    const [a, b] = parts;
    if (a === 127) return true;
    if (a === 10) return true;
    if (a === 192 && b === 168) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
    if (a === 100 && b >= 64 && b <= 127) return true;
    if (a === 169 && b === 254) return true;
    return false;
  }
  if (net.isIPv6(host)) {
    if (host === '::1') return true;
    if (host.startsWith('fc') || host.startsWith('fd') || host.startsWith('fe80')) return true;
    return false;
  }
  return false;
}

interface ProxyRequestBody {
  url: string;
  method?: 'GET' | 'POST';
  headers?: Record<string, string>;
  body?: string;
  timeoutMs?: number;
  maxBytes?: number;
}

function executeRouterRequest(reqBody: ProxyRequestBody): Promise<Record<string, unknown>> {
  return new Promise((resolve) => {
    const started = Date.now();
    let parsedUrl: URL;
    try {
      parsedUrl = new URL(reqBody.url);
    } catch {
      resolve({
        url: reqBody.url,
        reachable: false,
        latencyMs: Date.now() - started,
        errorType: 'InvalidUrl',
        errorMessage: 'Некорректный URL маршрутизатора',
      });
      return;
    }

    if (parsedUrl.protocol !== 'http:' && parsedUrl.protocol !== 'https:') {
      resolve({
        url: reqBody.url,
        reachable: false,
        latencyMs: Date.now() - started,
        errorType: 'UnsupportedProtocol',
        errorMessage: 'Поддерживается только HTTP и HTTPS',
      });
      return;
    }

    if (!isAllowedRouterHost(parsedUrl.hostname)) {
      resolve({
        url: reqBody.url,
        reachable: false,
        latencyMs: Date.now() - started,
        errorType: 'HostBlocked',
        errorMessage: `Адрес ${parsedUrl.hostname} не относится к локальной сети роутера (LocalHostPolicy)`,
      });
      return;
    }

    const method = reqBody.method === 'POST' ? 'POST' : 'GET';
    const timeoutMs = Math.min(Math.max(Number(reqBody.timeoutMs || 10000), 1000), 65000);
    const maxBytes = Math.min(Math.max(Number(reqBody.maxBytes || 262144), 1024), 4 * 1024 * 1024);

    const requestHeaders: Record<string, string> = {};
    if (reqBody.headers) {
      for (const [k, v] of Object.entries(reqBody.headers)) {
        if (typeof k === 'string' && typeof v === 'string') {
          requestHeaders[k] = v;
        }
      }
    }
    if (!requestHeaders['User-Agent']) {
      requestHeaders['User-Agent'] = 'HuaweiRouterInspector/1.0';
    }
    if (method === 'POST' && typeof reqBody.body === 'string') {
      requestHeaders['Content-Length'] = String(Buffer.byteLength(reqBody.body, 'utf8'));
    }

    const isHttps = parsedUrl.protocol === 'https:';
    const transport = isHttps ? https : http;
    const options: http.RequestOptions & { rejectUnauthorized?: boolean } = {
      protocol: parsedUrl.protocol,
      hostname: parsedUrl.hostname,
      port: parsedUrl.port ? Number(parsedUrl.port) : isHttps ? 443 : 80,
      path: `${parsedUrl.pathname}${parsedUrl.search}`,
      method,
      headers: requestHeaders,
      timeout: timeoutMs,
    };
    if (isHttps) {
      options.rejectUnauthorized = false;
    }

    let settled = false;
    const finish = (payload: Record<string, unknown>) => {
      if (settled) return;
      settled = true;
      resolve(payload);
    };

    const clientReq = transport.request(options, (res) => {
      const chunks: Buffer[] = [];
      let bytesRead = 0;
      let truncated = false;
      let readError: string | null = null;

      res.on('data', (chunk: Buffer) => {
        if (bytesRead >= maxBytes) {
          truncated = true;
          res.destroy();
          return;
        }
        const remaining = maxBytes - bytesRead;
        if (chunk.length > remaining) {
          chunks.push(chunk.subarray(0, remaining));
          bytesRead += remaining;
          truncated = true;
          res.destroy();
        } else {
          chunks.push(chunk);
          bytesRead += chunk.length;
        }
      });

      res.on('error', (err) => {
        if (!truncated) {
          readError = err.message || 'Read error';
        }
      });

      res.on('close', () => {
        const body = Buffer.concat(chunks).toString('utf8');
        const headerList: Array<{ name: string; value: string }> = [];
        for (const [name, rawVal] of Object.entries(res.headers)) {
          if (Array.isArray(rawVal)) {
            for (const item of rawVal) {
              headerList.push({ name, value: item });
            }
          } else if (typeof rawVal === 'string') {
            headerList.push({ name, value: rawVal });
          }
        }
        const rawLoc = res.headers['location'];
        const redirectLocation = Array.isArray(rawLoc) ? rawLoc[0] : rawLoc || null;
        const contentLenRaw = res.headers['content-length'];
        const contentLength =
          typeof contentLenRaw === 'string' && /^\d+$/.test(contentLenRaw)
            ? Number(contentLenRaw)
            : null;

        finish({
          url: reqBody.url,
          reachable: true,
          statusCode: res.statusCode ?? null,
          body,
          headers: headerList,
          redirectLocation,
          latencyMs: Date.now() - started,
          contentLength,
          truncated,
          bytesRead,
          readError,
          timedOut: false,
        });
      });
    });

    clientReq.on('timeout', () => {
      clientReq.destroy(new Error('Request timeout'));
      finish({
        url: reqBody.url,
        reachable: false,
        latencyMs: Date.now() - started,
        errorType: 'Timeout',
        errorMessage: `Таймаут ожидания ответа от ${parsedUrl.hostname} (${timeoutMs} мс)`,
        timedOut: true,
      });
    });

    clientReq.on('error', (err: NodeJS.ErrnoException) => {
      finish({
        url: reqBody.url,
        reachable: false,
        latencyMs: Date.now() - started,
        errorType: err.code || err.name || 'NetworkError',
        errorMessage: err.message || 'Ошибка соединения с маршрутизатором',
        timedOut: err.code === 'ETIMEDOUT',
      });
    });

    if (method === 'POST' && typeof reqBody.body === 'string') {
      clientReq.write(reqBody.body, 'utf8');
    }
    clientReq.end();
  });
}

async function startServer() {
  const app = express();
  app.use(express.json({ limit: '4mb' }));

  app.get('/api/health', (_req, res) => {
    res.json({ ok: true, service: 'huawei-router-inspector' });
  });

  app.post('/api/hilink/proxy', async (req, res) => {
    const body = req.body as ProxyRequestBody | undefined;
    if (!body || typeof body.url !== 'string') {
      res.status(400).json({ reachable: false, errorMessage: 'Отсутствует параметр url' });
      return;
    }
    const result = await executeRouterRequest(body);
    res.json(result);
  });

  if (!IS_PROD) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true, hmr: false },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.use((_req, res) => {
      const indexFile = path.join(distDir, 'index.html');
      if (fs.existsSync(indexFile)) {
        res.sendFile(indexFile);
      } else {
        res.status(404).send('Build output not found');
      }
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Huawei Router Inspector listening on http://0.0.0.0:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
