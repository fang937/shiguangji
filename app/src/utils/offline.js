/**
 * 离线缓存（MVP）：网络不可用时回显最近一次成功拉取的数据。
 * App 端后续可替换为 SQLite 实现完整离线读写与联网同步队列。
 */
const PREFIX = 'ss_offline_';

export function saveCache(key, data) {
  try {
    uni.setStorageSync(PREFIX + key, { time: Date.now(), data });
  } catch (e) {
    // 缓存写入失败不影响主流程
  }
}

export function readCache(key, maxAgeMs = 7 * 24 * 3600 * 1000) {
  try {
    const cached = uni.getStorageSync(PREFIX + key);
    if (!cached || !cached.time || Date.now() - cached.time > maxAgeMs)
      return null;
    return cached.data;
  } catch (e) {
    return null;
  }
}
