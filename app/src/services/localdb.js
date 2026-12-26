/**
 * 本地持久化：App 端使用 SQLite（敏感备注、离线待办、待同步队列），H5 退化为 storage。
 * 说明：云端不保存敏感备注；离线新增/编辑进入 outbox，联网后自动补传。
 */
import { todoApi } from '@/api/todo';
import { scheduleApi } from '@/api/schedule';

const DB_NAME = 'smart_schedule';
const DB_PATH = '_doc/smart_schedule.db';
const H5_TODO_KEY = 'ss_local_todos';
const H5_REMARK_KEY = 'ss_local_remarks';
const H5_OUTBOX_KEY = 'ss_outbox';

let opening = null;

function isNative() {
  return typeof plus !== 'undefined' && !!plus.sqlite;
}

function open() {
  if (!isNative()) return Promise.resolve(false);
  try {
    if (
      typeof plus.sqlite.isOpenDatabase === 'function' &&
      plus.sqlite.isOpenDatabase({ name: DB_NAME, path: DB_PATH })
    ) {
      return Promise.resolve(true);
    }
  } catch (e) {
    // ignore
  }
  if (!opening) {
    opening = new Promise((resolve) => {
      plus.sqlite.openDatabase({
        name: DB_NAME,
        path: DB_PATH,
        success: () => resolve(true),
        fail: () => {
          opening = null;
          resolve(false);
        }
      });
    });
  }
  return opening;
}

function exec(sql) {
  return new Promise((resolve) => {
    plus.sqlite.executeSql({
      name: DB_NAME,
      sql,
      success: () => resolve(true),
      fail: () => resolve(false)
    });
  });
}

function select(sql) {
  return new Promise((resolve) => {
    plus.sqlite.selectSql({
      name: DB_NAME,
      sql,
      success: (rows) => resolve(rows || []),
      fail: () => resolve([])
    });
  });
}

function quote(value) {
  return `'${String(value == null ? '' : value).replace(/'/g, "''")}'`;
}

export async function initLocalDb() {
  if (!isNative()) return false;
  const opened = await open();
  if (!opened) return false;
  await exec(
    'CREATE TABLE IF NOT EXISTS todo_cache (id TEXT PRIMARY KEY, payload TEXT, updated_at INTEGER)'
  );
  await exec(
    'CREATE TABLE IF NOT EXISTS local_remark (schedule_id TEXT PRIMARY KEY, content TEXT, updated_at INTEGER)'
  );
  await exec(
    'CREATE TABLE IF NOT EXISTS outbox (id TEXT PRIMARY KEY, action TEXT, payload TEXT, created_at INTEGER)'
  );
  return true;
}

/** 缓存服务端待办（用于断网回显） */
export async function cacheTodos(records) {
  const list = records || [];
  if (isNative()) {
    await initLocalDb();
    await exec('DELETE FROM todo_cache');
    for (const item of list) {
      await exec(
        `INSERT OR REPLACE INTO todo_cache (id, payload, updated_at) VALUES (${quote(
          item.id
        )}, ${quote(JSON.stringify(item))}, ${Date.now()})`
      );
    }
    return;
  }
  uni.setStorageSync(H5_TODO_KEY, list);
}

export async function readTodos(limit = 50) {
  if (isNative()) {
    await initLocalDb();
    const rows = await select(
      `SELECT payload FROM todo_cache ORDER BY updated_at DESC LIMIT ${Number(limit) || 50}`
    );
    return rows
      .map((row) => {
        try {
          return JSON.parse(row.payload);
        } catch (e) {
          return null;
        }
      })
      .filter(Boolean);
  }
  return uni.getStorageSync(H5_TODO_KEY) || [];
}

export async function saveLocalRemark(scheduleId, content) {
  if (isNative()) {
    await initLocalDb();
    await exec(
      `INSERT OR REPLACE INTO local_remark (schedule_id, content, updated_at) VALUES (${quote(
        scheduleId
      )}, ${quote(content)}, ${Date.now()})`
    );
    return;
  }
  const map = uni.getStorageSync(H5_REMARK_KEY) || {};
  map[String(scheduleId)] = content;
  uni.setStorageSync(H5_REMARK_KEY, map);
}

export async function getLocalRemark(scheduleId) {
  if (isNative()) {
    await initLocalDb();
    const rows = await select(
      `SELECT content FROM local_remark WHERE schedule_id = ${quote(scheduleId)} LIMIT 1`
    );
    return rows.length ? rows[0].content : '';
  }
  const map = uni.getStorageSync(H5_REMARK_KEY) || {};
  return map[String(scheduleId)] || '';
}

/** 离线写操作入队，联网后按顺序补传 */
export async function enqueue(action, payload) {
  const id = `${Date.now()}_${Math.random().toString(16).slice(2, 8)}`;
  if (isNative()) {
    await initLocalDb();
    await exec(
      `INSERT INTO outbox (id, action, payload, created_at) VALUES (${quote(id)}, ${quote(
        action
      )}, ${quote(JSON.stringify(payload))}, ${Date.now()})`
    );
    return id;
  }
  const list = uni.getStorageSync(H5_OUTBOX_KEY) || [];
  list.push({ id, action, payload, createdAt: Date.now() });
  uni.setStorageSync(H5_OUTBOX_KEY, list);
  return id;
}

export async function listOutbox() {
  if (isNative()) {
    await initLocalDb();
    const rows = await select(
      'SELECT id, action, payload, created_at FROM outbox ORDER BY created_at ASC'
    );
    return rows.map((row) => ({
      id: row.id,
      action: row.action,
      payload: JSON.parse(row.payload || '{}'),
      createdAt: row.created_at
    }));
  }
  return uni.getStorageSync(H5_OUTBOX_KEY) || [];
}

async function dequeue(id) {
  if (isNative()) {
    await exec(`DELETE FROM outbox WHERE id = ${quote(id)}`);
    return;
  }
  const list = (uni.getStorageSync(H5_OUTBOX_KEY) || []).filter(
    (item) => item.id !== id
  );
  uni.setStorageSync(H5_OUTBOX_KEY, list);
}

/**
 * 同步 outbox：逐条补传，成功即出队，失败保留等待下次。
 * @returns {Promise<{synced:number, pending:number}>}
 */
export async function syncOutbox() {
  const list = await listOutbox();
  let synced = 0;
  for (const item of list) {
    try {
      if (item.action === 'todo.create') {
        await todoApi.create(item.payload);
      } else if (item.action === 'todo.update') {
        await todoApi.update(item.payload.id, item.payload.body);
      } else if (item.action === 'schedule.update') {
        await scheduleApi.update(item.payload.id, item.payload.body);
      }
      await dequeue(item.id);
      synced += 1;
    } catch (e) {
      break;
    }
  }
  const remaining = await listOutbox();
  return { synced, pending: remaining.length };
}

/** 退出登录时清理本机缓存，避免账号切换后数据串号 */
export async function clearLocalData() {
  if (isNative()) {
    await initLocalDb();
    await exec('DELETE FROM todo_cache');
    await exec('DELETE FROM local_remark');
    await exec('DELETE FROM outbox');
    return;
  }
  uni.removeStorageSync(H5_TODO_KEY);
  uni.removeStorageSync(H5_REMARK_KEY);
  uni.removeStorageSync(H5_OUTBOX_KEY);
}
