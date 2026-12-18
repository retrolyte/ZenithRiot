// Checks the room server: pairing, relaying, bad codes, full rooms and leaving.
process.env.PORT = '0';
const assert = require('assert'), { WebSocket } = require('ws'), { server, wss, rooms } = require('../server.js');
const open = port => new Promise(ok => { const w = new WebSocket(`ws://127.0.0.1:${port}/ws`); w.q = []; w.wait = []; w.on('message', (d, b) => { const m = b ? d : JSON.parse(d); const n = w.wait.shift(); n ? n(m) : w.q.push(m); }); w.next = () => w.q.length ? Promise.resolve(w.q.shift()) : new Promise(r => w.wait.push(r)); w.tell = o => w.send(JSON.stringify(o)); w.on('open', () => ok(w)); });
(async () => {
  if (!server.listening) await new Promise(r => server.once('listening', r));
  const port = server.address().port, base = `http://127.0.0.1:${port}`;
  assert.equal(await (await fetch(base + '/health')).text(), 'ok');
  const page = await fetch(base + '/'); assert.equal(page.status, 200); assert.match(await page.text(), /Zenith/);
  for (const bad of ['/../server.js', '/..%2fserver.js', '/package.json', '/nope']) assert.equal((await fetch(base + bad)).status, 404);
  const a = await open(port); a.tell({ t: 'create', name: 'Ann', v: '1' }); const room = await a.next(); assert.match(room.code, /^\d{5}$/); assert.equal(room.me, 0);
  const x = await open(port); x.tell({ t: 'join', code: room.code, name: 'X', v: '2' }); assert.match((await x.next()).m, /versions/);
  const y = await open(port); y.tell({ t: 'join', code: 'abcde', name: 'X', v: '1' }); assert.match((await y.next()).m, /No room/);
  const b = await open(port); b.tell({ t: 'join', code: room.code, name: 'A very long name indeed', v: '1' });
  assert.equal((await b.next()).me, 1); assert.equal((await b.next()).name, 'Ann'); assert.equal((await a.next()).name, 'A very long ');
  const z = await open(port); z.tell({ t: 'join', code: room.code, name: 'Z', v: '1' }); assert.match((await z.next()).m, /full/);
  a.tell({ t: 'r', k: 'ping', a: 1 }); assert.equal((await b.next()).k, 'ping');
  b.send(Buffer.from([1, 2, 3])); assert.deepEqual([...(await a.next())], [1, 2, 3]);
  b.close(); assert.equal((await a.next()).t, 'gone'); await new Promise(r => setTimeout(r, 50)); assert.equal(rooms.size, 0);
  console.log('server tests passed'); wss.close(); server.close(); process.exit(0);
})().catch(e => { console.error(e); process.exit(1); });
