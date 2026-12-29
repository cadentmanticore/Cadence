// Resonance hub: public room search, room chat and structured sharing. No dependencies.
//   node server/resonance-hub.cjs        (PORT defaults to 8787; put it behind HTTPS)
// Everything is kept in memory and rooms vanish 2 minutes after the host stops pinging.
const http = require('http');
const crypto = require('crypto');

const rooms = new Map();
const hits = new Map();
const TTL = 120_000;
const BLOCKED = new Set(('porn porno pornography xxx nsfw sex sexy sexual nude nudes naked hentai onlyfans blowjob handjob cum dick cock ' +
  'penis vagina pussy boobs tits anal orgasm erotic fetish incest rape loli shota childporn pedo pedophile horny masturbate masturbation escort slut whore').split(' '));
const DISGUISE = { 0: 'o', 1: 'i', 3: 'e', 4: 'a', 5: 's', 7: 't', '@': 'a', $: 's', '!': 'i' };
const LINK = /(https?:\/\/|www\.|\b[a-z0-9-]+\.(com|net|org|io|gg|me|ly|xyz|app|co)\b)/i;

function clean(text) {
  const plain = [...String(text).toLowerCase()].map((c) => DISGUISE[c] || c).join('');
  const words = plain.split(/[^\p{L}]+/u).filter(Boolean);
  const spaced = [''];
  for (const w of words) (w.length === 1) ? (spaced[spaced.length - 1] += w) : spaced.push('');
  return ![...words, ...spaced].some((w) => BLOCKED.has(w) || BLOCKED.has(w.replace(/s+$/, '')));
}
const str = (v, n) => String(v ?? '').slice(0, n);
const limited = (key, max) => {
  const now = Date.now();
  const list = (hits.get(key) || []).filter((t) => now - t < 60_000);
  list.push(now);
  hits.set(key, list);
  return list.length > max;
};
const sweep = () => {
  const now = Date.now();
  for (const [code, r] of rooms) if (now - r.seen > TTL) rooms.delete(code);
  if (hits.size > 10_000) hits.clear();
};
setInterval(sweep, 30_000).unref();

/** Rebuild a shared item from known fields only. */
function share(input) {
  if (!input || !['songs', 'theme', 'sound', 'names'].includes(input.kind)) return null;
  const songs = (Array.isArray(input.songs) ? input.songs : []).slice(0, 200)
    .map((s) => ({ id: str(s.id, 80), title: str(s.title, 120), artist: str(s.artist, 80) }))
    .filter((s) => clean(`${s.title} ${s.artist}`));
  const data = {};
  for (const [k, v] of Object.entries(input.data || {}).slice(0, 12)) data[str(k, 30)] = str(v, 1000);
  return { kind: input.kind, title: str(input.title, 60), songs, data };
}

const server = http.createServer((req, res) => {
  const send = (status, body) => {
    res.writeHead(status, { 'content-type': 'application/json', 'x-content-type-options': 'nosniff' });
    res.end(typeof body === 'string' ? body : JSON.stringify(body));
  };
  const url = new URL(req.url, 'http://hub');
  const ip = req.socket.remoteAddress;
  if (limited(`ip:${ip}`, 600)) return send(429, 'Too many requests');
  let raw = '';
  req.on('data', (c) => { raw += c; if (raw.length > 120_000) req.destroy(); });
  req.on('end', () => {
    let body = {};
    try { if (raw) body = JSON.parse(raw); } catch { return send(400, 'Bad JSON'); }
    sweep();
    const [, root, code, sub] = url.pathname.split('/');
    if (root !== 'rooms') return send(404, 'Not found');

    if (!code && req.method === 'GET') {
      const q = str(url.searchParams.get('q'), 40).toLowerCase();
      const list = [...rooms.values()].filter((r) => r.listed && r.name.toLowerCase().includes(q)).slice(0, 50)
        .map((r) => ({ code: r.code, name: r.name, host: r.host, description: r.description, people: r.people, max: r.max, locked: !!r.key }));
      return send(200, { rooms: list });
    }
    if (!code && req.method === 'POST') {
      const id = str(body.code, 12).toUpperCase();
      if (!/^[A-Z0-9]{4,12}$/.test(id)) return send(400, 'Bad room code');
      const old = rooms.get(id);
      if (old && old.token !== body.token) return send(403, 'That room belongs to someone else');
      if (!old && (limited(`new:${ip}`, 6) || rooms.size >= 2000)) return send(429, 'Slow down');
      const name = str(body.name, 40), host = str(body.host, 24), description = str(body.description, 100);
      if (!clean(`${name} ${host} ${description}`)) return send(400, 'Blocked content');
      const room = {
        code: id, name, host, description, listed: !!body.listed, key: str(body.key, 40),
        people: Math.min(Math.max(body.people | 0, 1), 50), max: Math.min(Math.max(body.max | 0, 2), 50),
        slowMode: Math.min(Math.max(body.slowMode | 0, 1), 30), chat: body.chat !== false, sharing: body.sharing !== false,
        blockLinks: body.blockLinks !== false, token: old?.token || crypto.randomBytes(24).toString('hex'),
        messages: old?.messages || [], last: old?.last || new Map(), seen: Date.now(),
      };
      rooms.set(id, room);
      return send(200, { token: room.token });
    }

    const room = rooms.get(str(code, 12).toUpperCase());
    if (!room) return send(404, 'Room not found on this hub');
    if (req.method === 'DELETE' && !sub) {
      if (url.searchParams.get('token') !== room.token) return send(403, 'Not the host');
      rooms.delete(room.code);
      return send(200, {});
    }
    if (sub !== 'messages') return send(404, 'Not found');
    if (req.method === 'GET') {
      if (room.key && url.searchParams.get('key') !== room.key) {
        return send(limited(`guess:${ip}`, 10) ? 429 : 403, 'Wrong room password');
      }
      const after = Number(url.searchParams.get('after')) || 0;
      return send(200, { messages: room.messages.filter((m) => m.id > after) });
    }
    if (req.method === 'POST') {
      if (room.key && body.key !== room.key) return send(limited(`guess:${ip}`, 10) ? 429 : 403, 'Wrong room password');
      const from = str(body.from, 24), text = str(body.text, 400).trim();
      const item = body.share ? share(body.share) : null;
      const isHost = body.token === room.token;
      if (!isHost && text && !room.chat) return send(403, 'Chat is off in this room');
      if (!isHost && item && !room.sharing) return send(403, 'Sharing is off in this room');
      if (!text && !item) return send(400, 'Nothing to send');
      if (!clean(`${from} ${text} ${item?.title ?? ''}`)) return send(400, 'Blocked content');
      if (room.blockLinks && LINK.test(`${text} ${item?.title ?? ''}`)) return send(400, 'Links are not allowed here');
      const now = Date.now();
      // Slow mode follows the network address too, so changing names does not skip it.
      if (!isHost && now - (room.last.get(ip) || 0) < room.slowMode * 1000) return send(429, 'Slow mode: wait a moment');
      room.last.set(ip, now);
      const id = Math.max(now, (room.messages.at(-1)?.id || 0) + 1);
      room.messages.push({ id, from, text, share: item });
      if (room.messages.length > 200) room.messages.shift();
      return send(200, {});
    }
    send(405, 'Method not allowed');
  });
});

if (require.main === module) server.listen(process.env.PORT || 8787, () => console.log('Resonance hub on', server.address().port));
module.exports = { server, clean };
