import { WS_URL } from '@/config';
import { getToken } from '@/utils/auth';

let socketTask = null;
let connecting = false;
let retryTimer = null;

/** 建立 WebSocket 连接（握手鉴权：?token=xxx） */
export function connectNotify() {
  const token = getToken();
  if (!token || connecting) return;
  if (socketTask) return;

  connecting = true;
  socketTask = uni.connectSocket({
    url: `${WS_URL}?token=${encodeURIComponent(token)}`,
    complete: () => {}
  });

  socketTask.onOpen(() => {
    connecting = false;
    if (retryTimer) {
      clearTimeout(retryTimer);
      retryTimer = null;
    }
  });

  socketTask.onMessage((res) => {
    let payload = null;
    try {
      payload = JSON.parse(res.data);
    } catch (e) {
      return;
    }
    handleMessage(payload);
  });

  socketTask.onClose(() => {
    connecting = false;
    socketTask = null;
    scheduleRetry();
  });

  socketTask.onError(() => {
    connecting = false;
    socketTask = null;
    scheduleRetry();
  });
}

function scheduleRetry() {
  if (!getToken() || retryTimer) return;
  retryTimer = setTimeout(() => {
    retryTimer = null;
    connectNotify();
  }, 5000);
}

export function closeNotify() {
  if (retryTimer) {
    clearTimeout(retryTimer);
    retryTimer = null;
  }
  if (socketTask) {
    socketTask.close();
    socketTask = null;
  }
}

/**
 * 消息分发：好友申请 / 授权变更由即时提示；行程提醒交由系统通知
 */
function handleMessage(payload) {
  const type = payload && payload.type;
  if (type === 'friend_request') {
    uni.showToast({ title: '收到一条好友申请', icon: 'none' });
  } else if (type === 'grant_changed') {
    uni.showToast({ title: '好友授权发生变更', icon: 'none' });
  } else if (type === 'schedule_reminder') {
    const data = payload.data || {};
    uni.showModal({
      title: data.title || '行程提醒',
      content: `地点：${data.location || '未填写'}\n时间：${data.startTime || ''}`,
      showCancel: false,
      confirmText: '知道了'
    });
  }
  uni.$emit('notify', payload);
}
