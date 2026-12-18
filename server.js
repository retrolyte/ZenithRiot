// Zenith Riot server: hands out the game, pairs two players by room code, and passes their button presses along.
// It never runs the fight itself. Both players' devices do that, in step with each other.
'use strict';
const http = require('http'), fs = require('fs'), path = require('path'), zlib = require('zlib'), crypto = require('crypto');
const { WebSocketServer } = require('ws');

const PORT = process.env.PORT || 3000, PUB = path.join(__dirname, 'public');
const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.json': 'application/json', '.woff2': 'font/woff2', '.txt': 'text/plain; charset=utf-8', '.png': 'image/png' };
const MAX_ROOMS = 500, MAX_SOCKETS = 1200;

/* ---- files: listed once at startup, so a request can only ever name one of these ---- */
const files = new Map();
(function walk(dir) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, e.name);
    if (e.isDirectory()) walk(full);
    else files.set('/' + path.relative(PUB, full).split(path.sep).join('/'), { full, type: TYPES[path.extname(e.name)] || 'application/octet-stream' });
  }
})(PUB);
function load(f) {
  return f.ready ||= (async () => {
    const raw = await fs.promises.readFile(f.full);
    f.tag = '"' + crypto.createHash('sha1').update(raw).digest('hex').slice(0, 20) + '"';
    f.zip = /html|javascript|json|plain/.test(f.type);
    f.body = f.zip ? await new Promise((ok, no) => zlib.gzip(raw, { level: 6 }, (e, b) => e ? no(e) : ok(b))) : raw;
    return f;
  })().catch(e => { f.ready = null; throw e; });
}
const server = http.createServer(async (req, res) => {
  const url = (req.url || '/').split('?')[0];
  if (url === '/health') { res.writeHead(200, { 'content-type': 'text/plain' }); return res.end('ok'); }
  if (req.method !== 'GET' && req.method !== 'HEAD') { res.writeHead(405); return res.end(); }
  const f = files.get(url === '/' ? '/index.html' : url);
  if (!f) { res.writeHead(404, { 'content-type': 'text/plain' }); return res.end('Not found'); }
  try {
    await load(f);
    const h = { 'content-type': f.type, etag: f.tag, 'cache-control': 'no-cache', 'x-content-type-options': 'nosniff', vary: 'accept-encoding' };
    if (req.headers['if-none-match'] === f.tag) { res.writeHead(304, h); return res.end(); }
    let body = f.body;
    if (f.zip) { if (/\bgzip\b/.test(req.headers['accept-encoding'] || '')) h['content-encoding'] = 'gzip'; else body = zlib.gunzipSync(f.body); }
    h['content-length'] = body.length;
    res.writeHead(200, h); res.end(req.method === 'HEAD' ? undefined : body);
  } catch { res.writeHead(500); res.end(); }
});

/* ---- rooms ---- */
const rooms = new Map();
const wss = new WebSocketServer({ server, path: '/ws', maxPayload: 64 * 1024, perMessageDeflate: false });
const send = (ws, o) => { if (ws && ws.readyState === 1) ws.send(JSON.stringify(o)); };
const clean = s => (typeof s === 'string' ? s : '').replace(/[\u0000-\u001f\u007f]/g, '').trim().slice(0, 12) || 'Player';
function newCode() { for (let i = 0; i < 50; i++) { const c = String(crypto.randomInt(0, 100000)).padStart(5, '0'); if (!rooms.has(c)) return c; } return null; }
function fail(ws, m) { send(ws, { t: 'err', m }); ws.close(1000); }
function leave(ws) {
  const r = ws.room; if (!r) return; ws.room = null; rooms.delete(r.code);
  for (const p of r.p) if (p && p !== ws) { p.room = null; send(p, { t: 'gone' }); p.close(1000); }
}
wss.on('connection', ws => {
  if (wss.clients.size > MAX_SOCKETS) return ws.close(1013);
  ws.alive = true; ws.room = null; ws.budget = 400; ws.stamp = Date.now();
  const hello = setTimeout(() => { if (!ws.room) ws.close(1000); }, 15000);
  ws.on('pong', () => { ws.alive = true; });
  ws.on('error', () => {});
  ws.on('close', () => { clearTimeout(hello); leave(ws); });
  ws.on('message', (data, bin) => {
    // a fight needs about 60 small messages a second; allow plenty more, then drop the line
    const now = Date.now(); ws.budget = Math.min(400, ws.budget + (now - ws.stamp) * 0.2); ws.stamp = now;
    if (--ws.budget < 0) return ws.close(1008);
    const r = ws.room, other = r && r.p[ws === r.p[0] ? 1 : 0];
    if (bin) { if (other && other.readyState === 1 && data.length <= 64) other.send(data, { binary: true }); return; }
    let m; const text = data.toString(); try { m = JSON.parse(text); } catch { return; }
    if (!m || typeof m !== 'object') return;
    if (m.t === 'r') { if (other && other.readyState === 1) other.send(text); return; }
    if (r) return;
    if (m.t === 'create') {
      if (rooms.size >= MAX_ROOMS) return fail(ws, 'The server is full right now. Try again soon.');
      const code = newCode(); if (!code) return fail(ws, 'The server is full right now. Try again soon.');
      ws.name = clean(m.name); ws.room = { code, v: String(m.v), p: [ws, null] }; rooms.set(code, ws.room); send(ws, { t: 'room', code, me: 0 });
    } else if (m.t === 'join') {
      const q = rooms.get(String(m.code));
      if (!q) return fail(ws, 'No room has that code. Check it with your friend.');
      if (q.p[1]) return fail(ws, 'That room is already full.');
      if (q.v !== String(m.v)) return fail(ws, 'You and your friend have different versions of the game. Update both and try again.');
      ws.name = clean(m.name); ws.room = q; q.p[1] = ws;
      send(ws, { t: 'room', code: q.code, me: 1 }); send(ws, { t: 'peer', name: q.p[0].name }); send(q.p[0], { t: 'peer', name: ws.name });
    }
  });
});
const beat = setInterval(() => { for (const ws of wss.clients) { if (!ws.alive) { ws.terminate(); continue; } ws.alive = false; ws.ping(); } }, 15000);
wss.on('close', () => clearInterval(beat));
server.listen(PORT, () => console.log('Zenith Riot is up on port ' + server.address().port));
module.exports = { server, wss, rooms };
