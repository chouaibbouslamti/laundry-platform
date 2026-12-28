#!/usr/bin/env node
/**
 * Dependency-free static preview server for the Next.js export in `out/`.
 *
 * Mirrors how `next.config.js` exports routes (`trailingSlash: true`):
 *   /providers/       -> out/providers/index.html
 *   /sw.js            -> out/sw.js
 *   unknown path      -> out/404.html with HTTP 404
 *
 * Usage: node scripts/serve.mjs [port]   (default: PORT env or 3000)
 */
import { createServer } from 'node:http';
import { createReadStream, existsSync, statSync } from 'node:fs';
import { extname, join, normalize, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(fileURLToPath(new URL('../out', import.meta.url)));
const port = Number(process.argv[2] ?? process.env.PORT ?? 3000);

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.txt': 'text/plain; charset=utf-8',
  '.xml': 'application/xml; charset=utf-8',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
};

if (!existsSync(join(root, 'index.html'))) {
  console.error('No static export found in out/. Run `npm run build` first.');
  process.exit(1);
}

function resolveFile(pathname) {
  let decoded;
  try {
    decoded = decodeURIComponent(pathname);
  } catch {
    return null;
  }
  const safe = normalize(decoded).replace(/^(\.\.[/\\])+/, '');
  const target = resolve(root, `.${sep}${safe}`);
  if (target !== root && !target.startsWith(root + sep)) return null;

  if (existsSync(target)) {
    const stat = statSync(target);
    if (stat.isFile()) return target;
    if (stat.isDirectory()) {
      const index = join(target, 'index.html');
      if (existsSync(index)) return index;
    }
  }
  // Allow extensionless URLs (e.g. /providers -> out/providers/index.html or out/providers.html).
  const html = `${target}.html`;
  if (existsSync(html) && statSync(html).isFile()) return html;
  return null;
}

const server = createServer((req, res) => {
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    res.writeHead(405, { Allow: 'GET, HEAD' });
    res.end();
    return;
  }

  const { pathname } = new URL(req.url ?? '/', 'http://localhost');
  const file = resolveFile(pathname);

  if (!file) {
    const notFound = join(root, '404.html');
    res.writeHead(404, { 'Content-Type': 'text/html; charset=utf-8' });
    if (req.method === 'HEAD' || !existsSync(notFound)) {
      res.end();
    } else {
      createReadStream(notFound).pipe(res);
    }
    return;
  }

  const headers = {
    'Content-Type': MIME[extname(file).toLowerCase()] ?? 'application/octet-stream',
  };
  if (file.endsWith(`${sep}sw.js`) || file.endsWith('manifest.webmanifest')) {
    headers['Cache-Control'] = 'no-cache';
  }
  res.writeHead(200, headers);
  if (req.method === 'HEAD') {
    res.end();
  } else {
    createReadStream(file).pipe(res);
  }
});

server.listen(port, () => {
  console.log(`Serving frontend/out at http://localhost:${port}`);
});
