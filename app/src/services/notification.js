// Android uses the system notification listener, H5 only runs the demo.
let running = false;
let receiver = null;
let callback = null;
let lastKey = '';
let lastTime = 0;
let allowed = new Set();

/** 示例通知，用于 H5 联调与演示 */
const MOCK_NOTICES = [
  {
    pkg: 'com.tencent.mm',
    title: '课程通知',
    content: '明天下午三点图书馆三楼讨论大创项目，请携带电脑'
  },
  {
    pkg: 'com.taobao.taobao',
    title: '取件提醒',
    content: '您的快递已到菜鸟驿站，请在今晚22:00前取件'
  },
  {
    pkg: 'com.alibaba.android.dingtalk',
    title: '会议提醒',
    content: '下午14:00 在行政楼302开会，需提前10分钟到场'
  }
];

let cursor = 0;
export function isDemo() {
  // #ifdef H5
  return true;
  // #endif
  // #ifndef H5
  return false;
  // #endif
}

function service() {
  if (typeof plus === 'undefined' || !plus.android) return null;
  try {
    const cls = plus.android.importClass('com.smartschedule.notification.ScheduleListener');
    return cls && typeof cls.isConnected === 'function' ? cls : null;
  } catch {
    return null;
  }
}

export function listenerStatus() {
  if (isDemo()) return 'demo';
  const cls = service();
  if (!cls) return 'missing';
  try {
    return cls.isConnected() ? 'ready' : 'permission';
  } catch {
    return 'missing';
  }
}

export function openListenerSettings() {
  try {
    const Intent = plus.android.importClass('android.content.Intent');
    const activity = plus.android.runtimeMainActivity();
    plus.android.invoke(activity, 'startActivity', new Intent('android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS'));
  } catch {
    uni.showToast({ title: '请在系统设置中搜索「通知使用权」', icon: 'none' });
  }
}

function onPosted(sbn) {
  if (!running || !callback) return;
  try {
    const api = plus.android;
    const pkg = String(api.invoke(sbn, 'getPackageName'));
    if (!allowed.has(pkg)) return;
    const notice = api.invoke(sbn, 'getNotification');
    api.importClass(notice);
    const extras = notice.extras || api.getAttribute(notice, 'extras');
    if (!extras) return;
    const field = (key) => String(api.invoke(extras, 'getCharSequence', key) || '').trim();
    const title = field('android.title').slice(0, 80);
    const content = (field('android.bigText') || field('android.text')).slice(0, 300);
    if (!title && !content) return;
    const body = title + ' ' + content;
    if (/验证码|校验码|动态码|一次性密码|口令|密码|登录确认|支付确认|\b(?:OTP|PIN|verification code|passcode)\b/i.test(body)) return;
    const key = pkg + ':' + body;
    const time = Date.now();
    if (key === lastKey && time - lastTime < 60000) return;
    lastKey = key;
    lastTime = time;
    callback({ pkg, title, content, time });
  } catch {
    // A malformed system notification must not stop the listener.
  }
}

const notification = {
  start(handler, packages) {
    this.stop();
    allowed = new Set(packages);
    if (!isDemo()) {
      const cls = service();
      if (!cls || listenerStatus() !== 'ready') return false;
      try {
        receiver = plus.android.implements('java.util.function.Consumer', { accept: onPosted });
        if (!receiver || !cls.subscribe('|' + packages.join('|') + '|', receiver)) {
          this.stop();
          return false;
        }
      } catch {
        this.stop();
        return false;
      }
    }
    callback = handler;
    running = true;
    return true;
  },

  stop() {
    running = false;
    callback = null;
    allowed.clear();
    lastKey = '';
    if (receiver) {
      try {
        service()?.unsubscribe();
      } catch {
        // The system may have already disconnected.
      }
    }
    receiver = null;
  },

  simulate(packages) {
    if (!isDemo() || !running || !callback) return;
    const pool = MOCK_NOTICES.filter((item) => packages.includes(item.pkg));
    const notice = pool.length ? pool[cursor++ % pool.length] : { ...MOCK_NOTICES[0], pkg: packages[0] };
    callback({ ...notice, time: Date.now() });
  },

  isRunning() {
    return running && (isDemo() || listenerStatus() === 'ready');
  }
};

export function useNotification() {
  return notification;
}
