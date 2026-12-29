// Run: node app/tests/release139.mjs
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

async function load(name) {
  const source = readFileSync(new URL('../src/services/' + name + '.js', import.meta.url), 'utf8')
    .replace(/\/\/ #ifdef H5[\s\S]*?\/\/ #endif/g, '');
  return import('data:text/javascript;base64,' + Buffer.from(source).toString('base64'));
}

const cal = await load('calendar');
const notices = await load('notification');
function cursor(rows) {
  let row = -1;
  const get = i => Object.values(rows[row])[i];
  return {
    moveToNext: () => ++row < rows.length,
    getColumnIndex: key => Object.keys(rows[row]).indexOf(key),
    getLong: get, getInt: get, getString: get, close() {}
  };
}
const act = { checkSelfPermission: () => 0, getContentResolver: () => ({}) };
class Values { put(k,v) { this[k] = v; } }
function mockAndroid(invoke) {
  globalThis.plus = { android: {
    runtimeMainActivity: () => act, invoke,
    importClass: name => ({
      'android.net.Uri': { parse: s => s },
      'android.content.ContentValues': Values,
      'java.lang.Long': { valueOf: Number },
      'java.lang.Integer': { valueOf: Number }
    })[name]
  }};
}
const valid = { title: 'Test', startTime: '2026-12-29T10:00:00', endTime: '2026-12-29T11:00:00' };
test('only confirmed inserts count as written', async () => {
  let calls = 0;
  mockAndroid((_, method) => {
    if (method === 'query') return cursor([{_id: 8, calendar_access_level: 700, visible: 1}]);
    calls++;
    if (calls === 1) return null;
    if (calls === 2) throw Error('provider error');
    return 'content://com.android.calendar/events/9';
  });
  assert.deepEqual(await cal.exportToSystemCalendar([valid, valid, {}, valid]),
    { written: 1, skipped: 1, failed: 2 });
});
test('read-only, hidden and unknown access calendars are never used', async () => {
  let inserts = 0;
  mockAndroid((_, method) => {
    if (method === 'insert') inserts++;
    return cursor([{_id: 2, calendar_access_level: 200, visible: 1},
      {_id: 3, calendar_access_level: 700, visible: 0}, {_id: 4}]);
  });
  await assert.rejects(cal.exportToSystemCalendar([valid]), /没有可写/);
  assert.equal(inserts, 0);
});
test('null queries use fallback and do not silently return empty results', async () => {
  const read = () => cal.importFromSystemCalendar('2026-12-29','2026-12-29');
  mockAndroid((_, method, uri) => uri.endsWith('/events')
    ? cursor([{_id: 8, dtstart: Date.parse(valid.startTime), dtend: Date.parse(valid.endTime), title:'Test'}]) : null);
  assert.equal((await read())[0].title, 'Test');
  mockAndroid(() => null);
  await assert.rejects(read(), /查询失败/);
});
test('no false active state, app filtering, disconnect and stop', () => {
  const service = notices.useNotification();
  delete globalThis.plus;
  assert.equal(notices.listenerStatus(),'missing');
  assert.equal(service.start(() => {}, []),false);
  let connected = false, client = null;
  const cls = {isConnected: () => connected,
    subscribe: (apps,receiver) => { assert.equal(apps,'|school|'); client = receiver; return true; },
    unsubscribe: () => { client = null; }};
  globalThis.plus = {android: {
    importClass: () => cls, implements: (_,handler) => handler,
    invoke: (obj,key,arg) => obj[key](arg)
  }};
  assert.equal(notices.listenerStatus(),'permission');
  assert.equal(service.start(() => {}, []),false);
  connected = true;
  const received = [];
  assert.equal(service.start(n => received.push(n), ['school']),true);
  const post = (pkg, text) => client.accept({getPackageName: () => pkg,
    getNotification: () => ({extras:{getCharSequence: k => k === 'android.text' ? text : ''}})});
  post('other','Ignored'); post('school','验证码 123456');
  post('school','Study'); post('school','Study');
  assert.equal(received.length,1);
  assert.equal(received[0].content,'Study');
  connected = false;
  assert.equal(service.isRunning(), false);
  service.stop();
  assert.equal(client,null);
});
