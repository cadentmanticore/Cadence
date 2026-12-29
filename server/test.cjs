// node server/test.cjs
const assert = require('assert');
const { server, clean } = require('./resonance-hub.cjs');

server.listen(0, async () => {
  const base = `http://127.0.0.1:${server.address().port}`;
  const call = async (path, body, method) => {
    const r = await fetch(base + path, { method: method || (body ? 'POST' : 'GET'), body: body && JSON.stringify(body) });
    return { status: r.status, text: await r.text() };
  };
  assert(!clean('free p0rn here') && !clean('p o r n') && clean('Sussex classics'));
  const made = await call('/rooms', { code: 'ABCD12', name: 'Night drive', host: '@me', listed: true, key: 'k1', slowMode: 5 });
  const { token } = JSON.parse(made.text);
  assert.equal(made.status, 200);
  assert.equal((await call('/rooms', { code: 'ABCD12', name: 'Hijack', host: 'x', token: 'no' })).status, 403);
  assert(JSON.parse((await call('/rooms?q=night')).text).rooms[0].locked);
  assert.equal((await call('/rooms/ABCD12/messages?key=bad')).status, 403);
  const post = (extra) => call('/rooms/ABCD12/messages', { from: 'Guest-1', key: 'k1', ...extra });
  assert.equal((await post({ text: 'visit spam.com' })).status, 400);
  assert.equal((await post({ text: 'nude pics' })).status, 400);
  assert.equal((await post({ text: 'hello' })).status, 200);
  assert.equal((await post({ text: 'again' })).status, 429);
  assert.equal((await post({ text: 'host is not slowed', token })).status, 200);
  assert.equal(JSON.parse((await call('/rooms/ABCD12/messages?key=k1')).text).messages.length, 2);
  assert.equal((await call(`/rooms/ABCD12?token=${token}`, null, 'DELETE')).status, 200);
  console.log('hub tests passed');
  process.exit(0);
});
