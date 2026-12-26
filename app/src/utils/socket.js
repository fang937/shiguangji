import { getWsUrl } from '@/config';
import { getToken } from '@/utils/auth';
import { handleIncomingPush } from '@/services/push';
import { handleAppUpdateBroadcast } from '@/services/updater';

let socketTask = null;
let connecting = false;
let connected = false;
let retryTimer = null;
let heartbeatTimer = null;

export function isSocketConnected() {
  return connected;
}

/** 建立 WebSocket 长连接（握手鉴权：?token=xxx，带 30 秒心跳保活与断线重连） */
export function connectNotify() {
  const token = getToken();
  if (!token || connecting || socketTask) return;

  connecting = true;
  socketTask = uni.connectSocket({
    url: `${getWsUrl()}?token=${encodeURIComponent(token)}`,
    sslVerify: false,
    complete: () => {}
  });

  socketTask.onOpen(() => {
    connecting = false;
    connected = true;
    if (retryTimer) {
      clearTimeout(retryTimer);
      retryTimer = null;
    }
    startHeartbeat();
    uni.$emit('ws_status', { connected: true });
  });

  socketTask.onMessage((res) => {
    let payload = null;
    try {
      payload = JSON.parse(res.data);
    } catch (e) {
      return;
    }
    if (payload && payload.type === 'pong') return;
    if (payload && payload.type === 'app_update') {
      handleAppUpdateBroadcast(payload.data);
      return;
    }
    handleIncomingPush(payload);
  });

  socketTask.onClose(() => {
    cleanupSocket();
    scheduleRetry();
  });

  socketTask.onError(() => {
    cleanupSocket();
    scheduleRetry();
  });
}

function startHeartbeat() {
  stopHeartbeat();
  heartbeatTimer = setInterval(() => {
    if (socketTask && connected) {
      try {
        socketTask.send({ data: 'ping' });
      } catch (e) {
        // ignore
      }
    }
  }, 30000);
}

function stopHeartbeat() {
  if (heartbeatTimer) {
    clearInterval(heartbeatTimer);
    heartbeatTimer = null;
  }
}

function cleanupSocket() {
  stopHeartbeat();
  connecting = false;
  connected = false;
  socketTask = null;
  uni.$emit('ws_status', { connected: false });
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
  stopHeartbeat();
  if (socketTask) {
    try {
      socketTask.close();
    } catch (e) {
      // ignore
    }
    socketTask = null;
  }
  connecting = false;
  connected = false;
  uni.$emit('ws_status', { connected: false });
}
