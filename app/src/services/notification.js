/**
 * 无障碍通知抓取统一入口
 *
 * 说明：App 端最终需通过 UTS 原生插件（uni_modules/notification-listener）
 * 桥接 Android AccessibilityService；当前初版框架提供统一接口与 H5 模拟数据，
 * 后续接入插件时只需替换 start/stop 内部实现，页面无需改动。
 */

let running = false;
let listeners = new Set();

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
let nativePlugin = null;

function emit(notice) {
  listeners.forEach((fn) => {
    try {
      fn(notice);
    } catch (e) {
      // 单个监听器异常不影响其它监听器
    }
  });
}

/** 尝试加载原生无障碍插件（未集成时返回 null，H5 恒为 null） */
function loadNativePlugin() {
  if (nativePlugin) return nativePlugin;
  try {
    if (typeof uni !== 'undefined' && uni.requireNativePlugin) {
      const plugin = uni.requireNativePlugin('notification-listener');
      if (plugin && plugin.startListening) {
        nativePlugin = plugin;
      }
    }
  } catch (e) {
    nativePlugin = null;
  }
  return nativePlugin;
}

const notification = {
  /** 启动监听，listener(notice) 回调通知原文（支持多个订阅者） */
  start(callback) {
    if (callback) listeners.add(callback);
    if (running) return;
    running = true;

    const plugin = loadNativePlugin();
    if (plugin) {
      try {
        plugin.startListening((notice) => emit(notice));
        return;
      } catch (e) {
        // 插件异常时退回模拟模式，保证业务不中断
      }
    }
    // 未集成原生插件（H5/演示环境）时通过 simulate() 手动触发
  },

  /** 移除订阅者（页面卸载时调用） */
  off(callback) {
    if (callback) listeners.delete(callback);
  },

  stop() {
    running = false;
    if (nativePlugin && nativePlugin.stopListening) {
      try {
        nativePlugin.stopListening();
      } catch (e) {
        // 忽略：插件已销毁或未初始化
      }
    }
  },

  /**
   * 手动触发一条模拟通知（H5 调试用）
   * @param {string[]} pkgPool 允许模拟的包名，默认全部
   */
  simulate(pkgPool) {
    const pool =
      pkgPool && pkgPool.length
        ? MOCK_NOTICES.filter((item) => pkgPool.includes(item.pkg))
        : MOCK_NOTICES;
    if (!pool.length) return;
    const notice = pool[cursor % pool.length];
    cursor += 1;
    emit({ ...notice, time: Date.now() });
  },

  isRunning() {
    return running;
  }
};

export function useNotification() {
  return notification;
}
