/**
 * 统一多厂商推送服务：
 * 1. Android App-Plus：
 *    - 精准识别华为/荣耀/小米(红米)/OPPO(一加/真我)/vivo(iQOO)/魅族/三星等主流手机厂商；
 *    - 针对 Android 8.0+ 自动注册高优先级原生 NotificationChannel（smartschedule_important / smartschedule_share），
 *      与服务端 UniPush 2.0 厂商通道（HW / HO / XM / OP / VV / MZ）channelId 保持完全一致；
 *    - 通过原生 Notification.Builder 指定高优先级渠道发送横幅提醒（携带点击跳转 payload），异常时平滑降级到 plus.push.createMessage；
 *    - 提供厂商专属「系统通知设置」「自启动/后台保活白名单」「忽略电池优化」一键直达引导；
 * 2. H5 浏览器：支持 HTML5 Notification 系统通知 + 应用内可交互弹窗 + 未读角标同步；
 * 3. 完整支持所有后端推送类型：reminder / share_link / schedule_replan / friend_* / grant_* / system。
 */
import { pushApi } from '@/api/push';
import { isCurrentUserInQuietWindow } from '@/services/quietHours';
import { isLogin } from '@/utils/auth';

export const PUSH_CHANNEL_IMPORTANT = 'smartschedule_important';
export const PUSH_CHANNEL_SHARE = 'smartschedule_share';

export const ADAPTED_VENDORS = [
  { key: 'huawei', name: '华为', rom: 'HarmonyOS / EMUI' },
  { key: 'honor', name: '荣耀', rom: 'MagicOS' },
  { key: 'xiaomi', name: '小米', rom: 'HyperOS / MIUI' },
  { key: 'oppo', name: 'OPPO', rom: 'ColorOS / 一加 / 真我' },
  { key: 'vivo', name: 'vivo', rom: 'OriginOS / iQOO' },
  { key: 'meizu', name: '魅族', rom: 'Flyme' }
];

const VENDOR_PROFILES = {
  huawei: {
    key: 'huawei',
    label: '华为手机',
    rom: 'HarmonyOS / EMUI',
    tips: '建议在「应用启动管理」关闭自动管理并开启允许自启动、后台活动，同时开启横幅通知。',
    autostartActivities: [
      { pkg: 'com.huawei.systemmanager', cls: 'com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity' },
      { pkg: 'com.huawei.systemmanager', cls: 'com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity' },
      { pkg: 'com.huawei.systemmanager', cls: 'com.huawei.systemmanager.optimize.bootstart.BootStartActivity' }
    ]
  },
  honor: {
    key: 'honor',
    label: '荣耀手机',
    rom: 'MagicOS',
    tips: '建议在「应用启动管理」设为手动管理并开启自启动与后台活动，防止系统休眠断开提醒。',
    autostartActivities: [
      { pkg: 'com.hihonor.systemmanager', cls: 'com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity' },
      { pkg: 'com.huawei.systemmanager', cls: 'com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity' }
    ]
  },
  xiaomi: {
    key: 'xiaomi',
    label: '小米 / 红米',
    rom: 'HyperOS / MIUI',
    tips: '建议开启「自启动」并在「省电策略」选择无限制，同时允许「行程提醒与好友分享」悬浮通知。',
    autostartActivities: [
      { pkg: 'com.miui.securitycenter', cls: 'com.miui.permcenter.autostart.AutoStartManagementActivity' },
      { pkg: 'com.miui.securitycenter', cls: 'com.miui.powercenter.PowerSettings' }
    ]
  },
  oppo: {
    key: 'oppo',
    label: 'OPPO / 一加 / 真我',
    rom: 'ColorOS / RealmeUI',
    tips: '建议开启「允许自启动」与「允许完全后台行为」，并在通知管理中打开「横幅与锁屏显示」。',
    autostartActivities: [
      { pkg: 'com.coloros.safecenter', cls: 'com.coloros.safecenter.startupapp.StartupAppListActivity' },
      { pkg: 'com.coloros.safecenter', cls: 'com.coloros.safecenter.permission.startup.StartupAppListActivity' },
      { pkg: 'com.oplus.safecenter', cls: 'com.oplus.safecenter.startupapp.StartupAppListActivity' },
      { pkg: 'com.oppo.safe', cls: 'com.oppo.safe.permission.startup.StartupAppListActivity' }
    ]
  },
  vivo: {
    key: 'vivo',
    label: 'vivo / iQOO',
    rom: 'OriginOS / FuntouchOS',
    tips: '建议在「权限管理 → 自启动」及「后台高耗电」中放行拾光集，确保日程到点准时推送。',
    autostartActivities: [
      { pkg: 'com.iqoo.secure', cls: 'com.iqoo.secure.ui.phoneoptimize.BgStartUpManager' },
      { pkg: 'com.vivo.permissionmanager', cls: 'com.vivo.permissionmanager.activity.BgStartUpManagerActivity' },
      { pkg: 'com.iqoo.secure', cls: 'com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity' }
    ]
  },
  meizu: {
    key: 'meizu',
    label: '魅族手机',
    rom: 'Flyme',
    tips: '建议在「手机管家 → 权限管理 → 后台管理」设为保持后台运行并开启通知权限。',
    autostartActivities: [
      { pkg: 'com.meizu.safe', cls: 'com.meizu.safe.permission.SmartBGActivity' },
      { pkg: 'com.meizu.safe', cls: 'com.meizu.safe.security.SHOW_APPSEC' }
    ]
  },
  samsung: {
    key: 'samsung',
    label: '三星手机',
    rom: 'One UI',
    tips: '建议在「电池 → 后台使用限制」中将拾光集加入「永不休眠的应用程序」。',
    autostartActivities: [
      { pkg: 'com.samsung.android.lool', cls: 'com.samsung.android.sm.battery.ui.BatteryActivity' },
      { pkg: 'com.samsung.android.sm', cls: 'com.samsung.android.sm.ui.battery.BatteryActivity' }
    ]
  },
  android: {
    key: 'android',
    label: 'Android 设备',
    rom: 'Android',
    tips: '建议允许通知权限并将电池优化设为「不受限制」，确保实时推送稳定送达。',
    autostartActivities: []
  },
  h5: {
    key: 'h5',
    label: '浏览器端（H5）',
    rom: 'Web / PWA',
    tips: '支持浏览器系统通知弹窗；打包为 Android APK 后将自动启用华为/荣耀/小米/OPPO/vivo/魅族多厂商高优通知渠道。',
    autostartActivities: []
  }
};

let initialized = false;
let channelsReady = false;
let lastHandledLaunchKey = '';
let unreadCache = { total: 0, shareLink: 0, reminder: 0, social: 0 };

export function getUnreadCache() {
  return { ...unreadCache };
}

/** 识别当前设备手机厂商与 ROM 适配配置 */
export function getDeviceVendorInfo() {
  // #ifdef APP-PLUS
  try {
    if (typeof plus !== 'undefined' && plus.os && plus.os.name === 'Android') {
      const Build = plus.android.importClass('android.os.Build');
      const Version = plus.android.importClass('android.os.Build$VERSION');
      const brand = String(Build.BRAND || '').trim();
      const manufacturer = String(Build.MANUFACTURER || '').trim();
      const model = String(Build.MODEL || '').trim();
      const sdkInt = Number(Version.SDK_INT || 0);
      const release = String(Version.RELEASE || '');
      const combined = `${brand} ${manufacturer}`.toLowerCase();

      let key = 'android';
      if (combined.includes('honor')) key = 'honor';
      else if (combined.includes('huawei')) key = 'huawei';
      else if (
        combined.includes('xiaomi') ||
        combined.includes('redmi') ||
        combined.includes('poco')
      ) {
        key = 'xiaomi';
      } else if (
        combined.includes('oppo') ||
        combined.includes('oneplus') ||
        combined.includes('realme') ||
        combined.includes('oplus')
      ) {
        key = 'oppo';
      } else if (combined.includes('vivo') || combined.includes('iqoo')) {
        key = 'vivo';
      } else if (combined.includes('meizu')) key = 'meizu';
      else if (combined.includes('samsung')) key = 'samsung';

      const profile = VENDOR_PROFILES[key] || VENDOR_PROFILES.android;
      return {
        ...profile,
        isAndroid: true,
        brand: brand || manufacturer || 'Android',
        manufacturer: manufacturer || brand || 'Android',
        model,
        sdkInt,
        osVersion: `Android ${release || sdkInt} (API ${sdkInt})`,
        channelId: PUSH_CHANNEL_IMPORTANT
      };
    }
  } catch (e) {
    // ignore
  }
  return {
    ...VENDOR_PROFILES.android,
    isAndroid: true,
    brand: 'Android',
    manufacturer: 'Android',
    model: '',
    sdkInt: 0,
    osVersion: 'Android',
    channelId: PUSH_CHANNEL_IMPORTANT
  };
  // #endif

  // #ifndef APP-PLUS
  return {
    ...VENDOR_PROFILES.h5,
    isAndroid: false,
    brand: 'Web',
    manufacturer: 'Browser',
    model: '',
    sdkInt: 0,
    osVersion: 'H5',
    channelId: PUSH_CHANNEL_IMPORTANT
  };
  // #endif
}

/** 检测 Android 系统通知总开关是否开启 */
export function checkAndroidNotificationEnabled() {
  // #ifdef APP-PLUS
  try {
    if (typeof plus === 'undefined' || plus.os.name !== 'Android') return true;
    const main = plus.android.runtimeMainActivity();
    const Context = plus.android.importClass('android.content.Context');
    const nm = main.getSystemService(Context.NOTIFICATION_SERVICE);
    if (nm && typeof nm.areNotificationsEnabled === 'function') {
      return Boolean(nm.areNotificationsEnabled());
    }
  } catch (e) {
    // ignore
  }
  return true;
  // #endif
  // #ifndef APP-PLUS
  return getBrowserNotifyState() === 'granted';
  // #endif
}

/** 跳转到 Android 系统通知权限设置页（支持华为/小米/OPPO/vivo/荣耀/魅族） */
export function openSystemNotificationSettings() {
  // #ifdef APP-PLUS
  try {
    if (typeof plus === 'undefined' || plus.os.name !== 'Android') return false;
    const main = plus.android.runtimeMainActivity();
    const Intent = plus.android.importClass('android.content.Intent');
    const Settings = plus.android.importClass('android.provider.Settings');
    const Build = plus.android.importClass('android.os.Build');
    const Version = plus.android.importClass('android.os.Build$VERSION');
    const pkg = main.getPackageName();
    const intent = new Intent();
    if (Number(Version.SDK_INT || 0) >= 26) {
      intent.setAction(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
      intent.putExtra(Settings.EXTRA_APP_PACKAGE, pkg);
    } else {
      intent.setAction('android.settings.APP_NOTIFICATION_SETTINGS');
      intent.putExtra('app_package', pkg);
      intent.putExtra('app_uid', main.getApplicationInfo().uid);
    }
    main.startActivity(intent);
    return true;
  } catch (e) {
    return openAppDetailsSettings();
  }
  // #endif
  // #ifndef APP-PLUS
  uni.showToast({ title: '请在 Android App 内使用系统通知设置', icon: 'none' });
  return false;
  // #endif
}

/** 跳转到对应手机厂商的自启动 / 后台保活白名单设置页 */
export function openVendorAutostartSettings() {
  // #ifdef APP-PLUS
  try {
    if (typeof plus === 'undefined' || plus.os.name !== 'Android') return false;
    const main = plus.android.runtimeMainActivity();
    const Intent = plus.android.importClass('android.content.Intent');
    const ComponentName = plus.android.importClass('android.content.ComponentName');
    const vendor = getDeviceVendorInfo();
    const list = vendor.autostartActivities || [];
    for (let i = 0; i < list.length; i += 1) {
      const item = list[i];
      try {
        const intent = new Intent();
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.setComponent(new ComponentName(item.pkg, item.cls));
        main.startActivity(intent);
        return true;
      } catch (err) {
        // 尝试该厂商的下一个入口
      }
    }
    return openAppDetailsSettings();
  } catch (e) {
    return openAppDetailsSettings();
  }
  // #endif
  // #ifndef APP-PLUS
  uni.showToast({ title: '请在 Android App 内配置厂商自启动白名单', icon: 'none' });
  return false;
  // #endif
}

/** 请求加入 Android 电池优化白名单（防止息屏后断连） */
export function requestIgnoreBatteryOptimization() {
  // #ifdef APP-PLUS
  try {
    if (typeof plus === 'undefined' || plus.os.name !== 'Android') return false;
    const main = plus.android.runtimeMainActivity();
    const Intent = plus.android.importClass('android.content.Intent');
    const Settings = plus.android.importClass('android.provider.Settings');
    const Uri = plus.android.importClass('android.net.Uri');
    const pkg = main.getPackageName();
    try {
      const intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
      intent.setData(Uri.parse(`package:${pkg}`));
      main.startActivity(intent);
      return true;
    } catch (e1) {
      const fallback = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
      main.startActivity(fallback);
      return true;
    }
  } catch (e) {
    return openAppDetailsSettings();
  }
  // #endif
  // #ifndef APP-PLUS
  uni.showToast({ title: '请在 Android App 内配置电池优化白名单', icon: 'none' });
  return false;
  // #endif
}

function openAppDetailsSettings() {
  // #ifdef APP-PLUS
  try {
    const main = plus.android.runtimeMainActivity();
    const Intent = plus.android.importClass('android.content.Intent');
    const Settings = plus.android.importClass('android.provider.Settings');
    const Uri = plus.android.importClass('android.net.Uri');
    const intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
    intent.setData(Uri.parse(`package:${main.getPackageName()}`));
    main.startActivity(intent);
    return true;
  } catch (e) {
    return false;
  }
  // #endif
  // #ifndef APP-PLUS
  return false;
  // #endif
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

/** 登录后初始化推送通道（高优先级通知渠道 + 权限申请 + 厂商/CID 上报 + 监听） */
export function initPushClient() {
  if (!isLogin()) return;
  refreshUnreadCount();
  if (initialized) return;
  initialized = true;

  // #ifdef APP-PLUS
  ensureAndroidNotificationChannels();
  requestAndroidNotificationPermission();
  bindAppPushCid();
  bindNativePushListeners();
  checkLaunchPushPayload();
  // #endif
}

/** 检查点击系统通知栏冷启动/切回前台时携带的跳转参数 */
export function checkLaunchPushPayload() {
  // #ifdef APP-PLUS
  try {
    if (typeof plus === 'undefined' || plus.os.name !== 'Android') return;
    const main = plus.android.runtimeMainActivity();
    const intent = main && main.getIntent ? main.getIntent() : null;
    if (!intent) return;
    const raw =
      intent.getStringExtra('ss_push_payload') ||
      intent.getStringExtra('payload') ||
      '';
    if (!raw || raw === lastHandledLaunchKey) return;
    lastHandledLaunchKey = raw;
    try {
      intent.removeExtra('ss_push_payload');
      intent.removeExtra('payload');
    } catch (e) {
      // ignore
    }
    const payload = parsePayloadData(raw);
    if (payload && payload.type) {
      setTimeout(() => openPushTarget(payload), 260);
    }
  } catch (e) {
    // ignore
  }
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

/** 触发系统/浏览器级高优先级通知（Android 优先走原生多厂商 NotificationChannel，失败降级 plus.push） */
function showSystemNotification(title, body, payload) {
  // #ifdef APP-PLUS
  try {
    const channelId =
      payload && payload.type === 'share_link'
        ? PUSH_CHANNEL_SHARE
        : PUSH_CHANNEL_IMPORTANT;
    const deliveredNative = sendAndroidChannelNotification(
      title || '拾光集',
      body || title || '收到一条新消息',
      channelId,
      payload || {}
    );
    if (!deliveredNative && typeof plus !== 'undefined' && plus.push) {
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

// 历史版本的测试分享没有 test 标志，也没有可导入的链接。
export function canOpenPush(payload) {
  if (!payload) return false;
  const data = parsePayloadData(payload.data || payload.payload) || {};
  if (payload.type !== 'share_link') return data.test !== true;
  return !!String(data.link || data.shareCode || '').trim();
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

  if (!canOpenPush(payload)) {
    uni.showToast({ title: data?.test ? '测试消息，无需处理' : '此消息没有可导入的行程', icon: 'none' });
    return;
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

  // 免打扰时段内静默拦截提醒弹窗与系统横幅通知
  const suppressByQuiet =
    (type === 'reminder' || type === 'schedule_reminder' || type === 'schedule_replan') &&
    isCurrentUserInQuietWindow();
  if (suppressByQuiet) {
    uni.$emit('notify', payload);
    return;
  }

  showSystemNotification(title, content, payload);

  if (!canOpenPush(payload)) {
    uni.$emit('notify', payload);
    return;
  }
  if (type === 'share_link') {
    const link = data.link || data.shareCode || '';
    const fromName = data.fromNickname ? `好友「${data.fromNickname}」` : '好友';
    const count = data.count || 1;
    uni.showModal({
      title: data.test ? '行程分享推送测试' : '收到好友分享的行程',
      content: data.test
        ? '已收到一条示例行程。点击「立即查看」预览，确认复制后才会加入你的行程。'
        : `${fromName}发来 ${count} 条行程，已存入消息中心与好友页，点击「立即查看」可直接导入`,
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
/** 注册 Android 8.0+ 高优先级通知渠道（华为/荣耀/小米/OPPO/vivo/魅族均依赖高优渠道弹横幅） */
function ensureAndroidNotificationChannels() {
  if (channelsReady) return;
  try {
    if (typeof plus === 'undefined' || plus.os.name !== 'Android') return;
    const Version = plus.android.importClass('android.os.Build$VERSION');
    if (Number(Version.SDK_INT || 0) < 26) {
      channelsReady = true;
      return;
    }
    const main = plus.android.runtimeMainActivity();
    const Context = plus.android.importClass('android.content.Context');
    const NotificationManager = plus.android.importClass('android.app.NotificationManager');
    const NotificationChannel = plus.android.importClass('android.app.NotificationChannel');
    const Notification = plus.android.importClass('android.app.Notification');
    const nm = main.getSystemService(Context.NOTIFICATION_SERVICE);
    if (!nm) return;

    const defs = [
      {
        id: PUSH_CHANNEL_IMPORTANT,
        name: '行程提醒与重要通知',
        desc: '日程到点提醒、超时重排建议与系统重要通知（建议开启横幅与响铃）'
      },
      {
        id: PUSH_CHANNEL_SHARE,
        name: '好友分享与协同消息',
        desc: '好友发来的行程链接、好友申请及权限变更提醒'
      }
    ];
    defs.forEach((d) => {
      const ch = new NotificationChannel(d.id, d.name, NotificationManager.IMPORTANCE_HIGH);
      ch.setDescription(d.desc);
      ch.enableVibration(true);
      ch.enableLights(true);
      ch.setShowBadge(true);
      ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
      nm.createNotificationChannel(ch);
    });
    channelsReady = true;
  } catch (e) {
    // ignore
  }
}

/** 使用原生 Android Notification.Builder 按指定高优先级渠道发送系统横幅通知 */
function sendAndroidChannelNotification(title, body, channelId, payload) {
  try {
    if (typeof plus === 'undefined' || plus.os.name !== 'Android') return false;
    ensureAndroidNotificationChannels();
    const Version = plus.android.importClass('android.os.Build$VERSION');
    const sdkInt = Number(Version.SDK_INT || 0);
    if (sdkInt < 26) return false;

    const main = plus.android.runtimeMainActivity();
    const Context = plus.android.importClass('android.content.Context');
    const Intent = plus.android.importClass('android.content.Intent');
    const PendingIntent = plus.android.importClass('android.app.PendingIntent');
    const Notification = plus.android.importClass('android.app.Notification');
    const nm = main.getSystemService(Context.NOTIFICATION_SERVICE);
    if (!nm) return false;

    const pm = main.getPackageManager();
    const launchIntent = pm.getLaunchIntentForPackage(main.getPackageName());
    let pendingIntent = null;
    if (launchIntent) {
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
      launchIntent.putExtra('ss_push_payload', JSON.stringify(payload || {}));
      const reqCode = Math.floor(Date.now() % 1000000);
      const flags =
        sdkInt >= 23
          ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
          : PendingIntent.FLAG_UPDATE_CURRENT;
      pendingIntent = PendingIntent.getActivity(main, reqCode, launchIntent, flags);
    }

    const Builder = plus.android.importClass('android.app.Notification$Builder');
    const builder = new Builder(main, channelId || PUSH_CHANNEL_IMPORTANT);
    builder.setContentTitle(title);
    builder.setContentText(body);
    builder.setTicker(title);
    builder.setAutoCancel(true);
    builder.setDefaults(Notification.DEFAULT_ALL);
    builder.setPriority(Notification.PRIORITY_HIGH);
    builder.setSmallIcon(main.getApplicationInfo().icon);
    if (pendingIntent) {
      builder.setContentIntent(pendingIntent);
    }
    const notifyId = Number((payload && payload.messageId) || Math.floor(Date.now() % 1000000));
    nm.notify(notifyId, builder.build());
    return true;
  } catch (e) {
    return false;
  }
}

function requestAndroidNotificationPermission() {
  try {
    if (plus.os.name !== 'Android') return;
    const Version = plus.android.importClass('android.os.Build$VERSION');
    if (Number(Version.SDK_INT || 0) >= 33) {
      plus.android.requestPermissions(['android.permission.POST_NOTIFICATIONS']);
    }
  } catch (e) {
    // ignore
  }
}

function bindAppPushCid() {
  const vendor = getDeviceVendorInfo();
  const deviceMeta = {
    brand: vendor.brand,
    manufacturer: vendor.manufacturer,
    model: vendor.model,
    osVersion: vendor.osVersion
  };
  const upload = (cid) => {
    const finalCid =
      cid ||
      `android_${vendor.key}_${String(vendor.model || 'device').replace(/\s+/g, '_')}`;
    if (finalCid && isLogin()) {
      pushApi.bindCid(finalCid, deviceMeta).catch(() => {});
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
        return;
      }
      const info = plus.push.getClientInfo();
      upload(info && info.clientid);
      return;
    }
  } catch (e) {
    // ignore
  }
  upload('');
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
