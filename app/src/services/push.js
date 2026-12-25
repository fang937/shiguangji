/**
 * 统一推送服务：
 * 1. Android App-Plus：申请通知权限、获取并绑定 UniPush CID、监听点击/透传、创建系统通知栏提醒
 * 2. H5 浏览器：支持 HTML5 Notification 系统通知 + 应用内可交互弹窗 + 未读角标同步
 * 3. 完整支持所有后端推送类型：reminder / share_link / schedule_replan / friend_* / grant_* / system
 */
import { pushApi } from '@/api/push';
import { isLogin } from '@/utils/auth';

let initialized = false;
let unreadCache = { total: 0, shareLink: 0, reminder: 0, social: 0 };

export function getUnreadCache() {
  return { ...unreadCache };
}

/** 从服务端拉取最新未读数，同步 TabBar 角标并广播事件 */
export async function refreshUnreadCount() {
  if (!isLogin()) {
    unreadCache = { total: 0, shareLink: 0, reminder: 0, social: 0 };
    syncTabBadge(0);
    return unreadCache;
  }
  try {
    const counts = await pushApi.unreadCount();
    if (counts) {
      unreadCache = {
        total: Number(counts.total || 0),
        shareLink: Number(counts.shareLink || 0),
        reminder: Number(counts.reminder || 0),
        social: Number(counts.social || 0)
      };
      syncTabBadge(unreadCache.total);
      uni.$emit('unread_updated', unreadCache);
    }
  } catch (e) {
    // 忽略静默刷新失败
  }
  return unreadCache;
}

/** 同步底部「我的」tab 的未读红点角标 */
function syncTabBadge(total) {
  try {
    if (total > 0) {
      uni.setTabBarBadge({
        index: 4,
        text: total > 99 ? '99+' : String(total),
        fail: () => {}
      });
    } else {
      uni.removeTabBarBadge({ index: 4, fail: () => {} });
    }
  } catch (e) {
    // 非 tabBar 页面调用静默忽略
  }
}

/** 登录后初始化推送通道（UniPush CID 绑定 + 原生推送监听） */
export function initPushClient() {
  if (!isLogin()) return;
  refreshUnreadCount();
  if (initialized) return;
  initialized = true;

  // #ifdef APP-PLUS
  requestAndroidNotificationPermission();
  bindAppPushCid();
  bindNativePushListeners();
  // #endif
}

export function resetPushState() {
  unreadCache = { total: 0, shareLink: 0, reminder: 0, social: 0 };
  syncTabBadge(0);
}

/** 查询/请求 H5 浏览器通知权限 */
export function getBrowserNotifyState() {
  // #ifdef H5
  if (typeof window === 'undefined' || !('Notification' in window)) {
    return 'unsupported';
  }
  return window.Notification.permission;
  // #endif
  // #ifndef H5
  return 'native';
  // #endif
}

export async function requestBrowserNotifyPermission() {
  // #ifdef H5
  if (typeof window === 'undefined' || !('Notification' in window)) {
    return 'unsupported';
  }
  if (window.Notification.permission === 'granted') {
    return 'granted';
  }
  try {
    return await window.Notification.requestPermission();
  } catch (e) {
    return 'denied';
  }
  // #endif
  // #ifndef H5
  return 'native';
  // #endif
}

/** 触发系统/浏览器级本地通知 */
function showSystemNotification(title, body, payload) {
  // #ifdef APP-PLUS
  try {
    if (typeof plus !== 'undefined' && plus.push) {
      plus.push.createMessage(body || title, JSON.stringify(payload || {}), {
        title: title || '拾光集',
        cover: false,
        sound: 'system'
      });
    }
    if (typeof plus !== 'undefined' && plus.device) {
      plus.device.vibrate(180);
    }
  } catch (e) {
    // ignore
  }
  // #endif

  // #ifdef H5
  try {
    if (
      typeof window !== 'undefined' &&
      'Notification' in window &&
      window.Notification.permission === 'granted'
    ) {
      const n = new window.Notification(title || '拾光集通知', {
        body: body || '',
        tag: `ss_${(payload && payload.messageId) || Date.now()}`
      });
      n.onclick = () => {
        window.focus();
        openPushTarget(payload);
        n.close();
      };
    }
  } catch (e) {
    // ignore
  }
  // #endif
}

/** 根据推送消息类型跳转到对应页面 */
export function openPushTarget(payload) {
  if (!payload) return;
  const type = payload.type;
  const data = parsePayloadData(payload.data || payload.payload);
  const msgId = payload.messageId || payload.id;
  if (msgId) {
    pushApi.markRead(msgId).then(() => refreshUnreadCount()).catch(() => {});
  }

  if (type === 'share_link') {
    const link = data.link || data.shareCode || '';
    if (link) {
      uni.setStorageSync('share_pending_link', link);
    }
    uni.navigateTo({
      url: '/pages/share/paste',
      fail: () => uni.switchTab({ url: '/pages/schedule/index' })
    });
    return;
  }
  if (
    type === 'friend_request' ||
    type === 'friend_accepted' ||
    type === 'friend_rejected'
  ) {
    uni.switchTab({ url: '/pages/friend/list' });
    return;
  }
  if (type === 'grant_changed' || type === 'grant_revoked') {
    uni.navigateTo({
      url: '/pages/grant/index',
      fail: () => uni.switchTab({ url: '/pages/friend/list' })
    });
    return;
  }
  if (type === 'reminder' || type === 'schedule_replan') {
    uni.switchTab({ url: '/pages/schedule/index' });
    return;
  }
  uni.navigateTo({
    url: '/pages/message/index',
    fail: () => {}
  });
}

export function parsePayloadData(raw) {
  if (!raw) return {};
  if (typeof raw === 'object') return raw;
  try {
    return JSON.parse(raw);
  } catch (e) {
    return {};
  }
}

/** 处理收到的实时 WebSocket 推送消息 */
export function handleIncomingPush(payload) {
  if (!payload || payload.type === 'pong') return;
  const type = payload.type;
  const data = parsePayloadData(payload.data);
  const title = payload.title || defaultTitle(type);
  const content = payload.content || data.message || data.title || title;

  // 立即刷新未读数与角标，并通知所有订阅页面（首页/好友页/消息中心）
  refreshUnreadCount();
  showSystemNotification(title, content, payload);

  if (type === 'share_link') {
    const link = data.link || '';
    const fromName = data.fromNickname ? `好友「${data.fromNickname}」` : '好友';
    const count = data.count || 1;
    uni.showModal({
      title: '收到好友分享的行程',
      content: `${fromName}发来 ${count} 条行程，已存入消息中心与好友页，点击「立即查看」可直接导入`,
      confirmText: '立即查看',
      cancelText: '稍后查看',
      success: (res) => {
        if (res.confirm) {
          if (payload.messageId) {
            pushApi.markRead(payload.messageId).then(() => refreshUnreadCount()).catch(() => {});
          }
          uni.setStorageSync('share_pending_link', link);
          uni.navigateTo({
            url: '/pages/share/paste',
            fail: () => uni.switchTab({ url: '/pages/schedule/index' })
          });
        }
      }
    });
  } else if (type === 'reminder' || type === 'schedule_reminder') {
    uni.showModal({
      title: title || '行程提醒',
      content: `${content}${data.location ? `\n地点：${data.location}` : ''}`,
      confirmText: '查看行程',
      cancelText: '知道了',
      success: (res) => {
        if (payload.messageId) {
          pushApi.markRead(payload.messageId).then(() => refreshUnreadCount()).catch(() => {});
        }
        if (res.confirm) {
          uni.switchTab({ url: '/pages/schedule/index' });
        }
      }
    });
  } else if (type === 'schedule_replan') {
    uni.showModal({
      title: '行程超时重排建议',
      content,
      confirmText: '去查看',
      cancelText: '忽略',
      success: (res) => {
        if (res.confirm) {
          uni.switchTab({ url: '/pages/schedule/index' });
        }
      }
    });
  } else if (type === 'friend_request') {
    uni.showToast({ title: content || '收到一条好友申请', icon: 'none', duration: 2800 });
  } else if (type === 'friend_accepted' || type === 'friend_rejected') {
    uni.showToast({ title: content, icon: 'none', duration: 2800 });
  } else if (type === 'grant_changed' || type === 'grant_revoked') {
    uni.showToast({ title: content, icon: 'none', duration: 2800 });
  } else {
    uni.showToast({ title: `${title}：${content}`.slice(0, 36), icon: 'none', duration: 2800 });
  }

  uni.$emit('notify', payload);
}

function defaultTitle(type) {
  const map = {
    reminder: '行程提醒',
    share_link: '收到好友分享的行程',
    friend_request: '新的好友申请',
    friend_accepted: '好友申请已通过',
    friend_rejected: '好友申请未通过',
    grant_changed: '行程授权变更',
    grant_revoked: '行程授权已撤回',
    schedule_replan: '行程重排建议',
    system: '系统通知'
  };
  return map[type] || '拾光集通知';
}

// #ifdef APP-PLUS
function requestAndroidNotificationPermission() {
  try {
    if (plus.os.name !== 'Android') return;
    const Build = plus.android.importClass('android.os.Build');
    if (Build.VERSION.SDK_INT >= 33) {
      plus.android.requestPermissions(['android.permission.POST_NOTIFICATIONS']);
    }
  } catch (e) {
    // ignore
  }
}

function bindAppPushCid() {
  const upload = (cid) => {
    if (cid && isLogin()) {
      pushApi.bindCid(cid).catch(() => {});
    }
  };
  if (typeof uni.getPushClientId === 'function') {
    uni.getPushClientId({
      success: (res) => upload(res && res.cid),
      fail: () => fallbackPlusCid(upload)
    });
  } else {
    fallbackPlusCid(upload);
  }
}

function fallbackPlusCid(upload) {
  try {
    if (typeof plus !== 'undefined' && plus.push) {
      if (typeof plus.push.getClientInfoAsync === 'function') {
        plus.push.getClientInfoAsync((info) => upload(info && info.clientid));
      } else {
        const info = plus.push.getClientInfo();
        upload(info && info.clientid);
      }
    }
  } catch (e) {
    // ignore
  }
}

function bindNativePushListeners() {
  if (typeof uni.onPushMessage === 'function') {
    uni.onPushMessage((res) => {
      const payload = parsePayloadData(res && res.data && res.data.payload);
      if (res && res.type === 'click') {
        openPushTarget(payload);
      } else {
        refreshUnreadCount();
      }
    });
  }
  try {
    if (typeof plus !== 'undefined' && plus.push) {
      plus.push.addEventListener('click', (msg) => {
        const payload = parsePayloadData(msg && msg.payload);
        openPushTarget(payload);
      });
      plus.push.addEventListener('receive', (msg) => {
        refreshUnreadCount();
        const payload = parsePayloadData(msg && msg.payload);
        if (payload && payload.type) {
          uni.$emit('notify', payload);
        }
      });
    }
  } catch (e) {
    // ignore
  }
}
// #endif
