<template>
  <view class="page msg-page">
    <view class="status-banner">
      <view class="row gap-s">
        <view class="status-dot" :class="{ online: wsOnline }"></view>
        <view class="flex-1">
          <view class="status-title">
            {{ wsOnline ? '实时推送通道已连接' : '站内推送收件箱已就绪' }}
          </view>
          <view class="status-sub">
            {{
              unreadTotal > 0
                ? `当前有 ${unreadTotal} 条未读消息，离线也不会丢失`
                : '提醒、好友申请与行程分享均实时推送并留存'
            }}
          </view>
        </view>
      </view>
      <view class="status-actions">
        <view
          v-if="showBrowserNotifyBtn"
          class="btn-17 sm"
          @click="enableBrowserNotify"
        >
          <view class="text-container">
            <text class="text">开启浏览器弹窗</text>
          </view>
        </view>
        <!-- #ifdef APP-PLUS -->
        <view
          v-if="!notifyEnabled"
          class="btn-17 sm"
          @click="openNotifySettings"
        >
          <view class="text-container"><text class="text">开启系统通知</text></view>
        </view>
        <view class="btn-17 sm" @click="openAutostart">
          <view class="text-container"><text class="text">后台保活设置</text></view>
        </view>
        <!-- #endif -->
        <view class="btn-17 sm" @click="sendTestPush">
          <view class="text-container">
            <text class="text">{{ testing ? '推送中...' : '测试推送' }}</text>
          </view>
        </view>
      </view>
    </view>

    <view class="segmented">
      <view
        v-for="tab in tabs"
        :key="tab.value"
        class="segmented-item"
        :class="{ active: activeType === tab.value }"
        @click="changeTab(tab.value)"
      >
        <text>{{ tab.label }}</text>
        <text v-if="tabBadge(tab.value) > 0" class="tab-dot">
          {{ tabBadge(tab.value) > 99 ? '99+' : tabBadge(tab.value) }}
        </text>
      </view>
    </view>

    <view class="toolbar">
      <text class="muted">共 {{ total }} 条消息</text>
      <text
        v-if="unreadTotal > 0"
        class="btn-text"
        @click="markAllRead"
      >
        全部标为已读
      </text>
    </view>

    <view v-if="list.length === 0 && !loading" class="card">
      <view class="empty">
        暂无推送消息，点击「测试推送」体验
      </view>
    </view>

    <view
      v-for="item in list"
      :key="item.id"
      class="card msg-card"
      :class="{ unread: item.isRead === 0 }"
    >
      <view class="msg-head">
        <view class="msg-icon" :class="iconBg(item.type)">
          <view class="li-icon li-sm" :class="iconSvg(item.type)"></view>
        </view>
        <view class="msg-main">
          <view class="row-between">
            <view class="row gap-xs flex-1">
              <view v-if="item.isRead === 0" class="unread-dot"></view>
              <text class="msg-title">{{ item.title }}</text>
            </view>
            <text class="msg-time">{{ formatTime(item.createTime) }}</text>
          </view>
          <view class="msg-content">{{ item.content }}</view>
        </view>
      </view>

      <view class="msg-footer">
        <view class="channel-tags">
          <text class="tag info">{{ typeLabel(item.type) }}</text>
          <text v-if="item.isRead === 0" class="tag warn">未读</text>
        </view>
        <view class="row gap-s">
          <template v-if="canOpenPush(item)">
            <view
              v-if="item.type === 'share_link'"
              class="btn-17 xs mini-action"
              @click="handleAction(item)"
            >
              <view class="text-container"><text class="text">查看并导入</text></view>
            </view>
            <view
              v-else-if="item.type === 'friend_request'"
              class="btn-17 xs mini-action"
              @click="handleAction(item)"
            >
              <view class="text-container"><text class="text">去处理</text></view>
            </view>
            <view
              v-else-if="item.type === 'reminder' || item.type === 'schedule_replan'"
              class="btn-17 xs mini-action"
              @click="handleAction(item)"
            >
              <view class="text-container"><text class="text">看行程</text></view>
            </view>
            <view
              v-else-if="item.type === 'grant_changed' || item.type === 'grant_revoked'"
              class="btn-17 xs mini-action"
              @click="handleAction(item)"
            >
              <view class="text-container"><text class="text">看授权</text></view>
            </view>
          </template>
          <view
            v-if="item.isRead === 0"
            class="btn-17 xs mini-action"
            @click="markOneRead(item)"
          >
            <view class="text-container"><text class="text">已读</text></view>
          </view>
          <view class="btn-17 xs mini-action" @click="removeItem(item)">
            <view class="text-container"><text class="text">删除</text></view>
          </view>
        </view>
      </view>
    </view>

    <view v-if="hasMore && list.length > 0" class="load-more" @click="loadMore">
      {{ loading ? '加载中...' : '加载更多消息' }}
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app';
import { pushApi } from '@/api/push';
import {
  canOpenPush,
  checkAndroidNotificationEnabled,
  getBrowserNotifyState,
  openPushTarget,
  openSystemNotificationSettings,
  openVendorAutostartSettings,
  refreshUnreadCount,
  requestBrowserNotifyPermission
} from '@/services/push';
import { isSocketConnected } from '@/utils/socket';
import { requireLogin } from '@/utils/auth';
import { formatTime } from '@/utils/format';

const tabs = [
  { label: '全部', value: '' },
  { label: '行程分享', value: 'share' },
  { label: '提醒', value: 'reminder' },
  { label: '好友授权', value: 'social' }
];

const activeType = ref('');
const list = ref([]);
const total = ref(0);
const current = ref(1);
const size = 15;
const loading = ref(false);
const hasMore = ref(false);
const testing = ref(false);
const wsOnline = ref(isSocketConnected());
const unread = ref({ total: 0, shareLink: 0, reminder: 0, social: 0 });
const browserNotifyState = ref(getBrowserNotifyState());
const notifyEnabled = ref(checkAndroidNotificationEnabled());

const unreadTotal = computed(() => Number(unread.value.total || 0));
const showBrowserNotifyBtn = computed(
  () =>
    browserNotifyState.value === 'default' ||
    browserNotifyState.value === 'denied'
);

function tabBadge(value) {
  if (value === '') return unread.value.total || 0;
  if (value === 'share') return unread.value.shareLink || 0;
  if (value === 'reminder') return unread.value.reminder || 0;
  if (value === 'social') return unread.value.social || 0;
  return 0;
}

function iconSvg(type) {
  if (type === 'share_link') return 'li-share';
  if (type === 'reminder' || type === 'schedule_replan') return 'li-clock';
  if (type && type.startsWith('friend_')) return 'li-users';
  if (type && type.startsWith('grant_')) return 'li-shield-blue';
  return 'li-bell-green';
}

function iconBg(type) {
  if (type === 'share_link') return 'ic-sky';
  if (type === 'reminder' || type === 'schedule_replan') return 'ic-amber';
  if (type && type.startsWith('friend_')) return 'ic-green';
  if (type && type.startsWith('grant_')) return 'ic-sky';
  return 'ic-green';
}

function typeLabel(type) {
  const map = {
    share_link: '好友分享',
    reminder: '行程提醒',
    schedule_replan: '重排建议',
    friend_request: '好友申请',
    friend_accepted: '好友通过',
    friend_rejected: '申请未通过',
    grant_changed: '授权变更',
    grant_revoked: '授权撤回',
    system: '系统推送'
  };
  return map[type] || '通知';
}

async function load(reset = true) {
  if (!requireLogin()) return;
  if (reset) {
    current.value = 1;
    list.value = [];
  }
  loading.value = true;
  try {
    const [page, counts, status] = await Promise.all([
      pushApi.messages({
        type: activeType.value || undefined,
        current: current.value,
        size
      }),
      refreshUnreadCount(),
      pushApi.status().catch(() => null)
    ]);
    const records = (page && page.records) || [];
    list.value = reset ? records : list.value.concat(records);
    total.value = (page && page.total) || 0;
    hasMore.value = list.value.length < total.value;
    if (counts) unread.value = counts;
    wsOnline.value = isSocketConnected() || !!(status && status.wsOnline);
  } finally {
    loading.value = false;
  }
}

function changeTab(val) {
  activeType.value = val;
  load(true);
}

function loadMore() {
  if (loading.value || !hasMore.value) return;
  current.value += 1;
  load(false);
}

async function handleAction(item) {
  openPushTarget(item);
}

async function markOneRead(item) {
  await pushApi.markRead(item.id);
  item.isRead = 1;
  unread.value = await refreshUnreadCount();
}

async function markAllRead() {
  await pushApi.markAllRead(activeType.value || undefined);
  uni.showToast({ title: '已全部标为已读', icon: 'none' });
  load(true);
}

async function removeItem(item) {
  await pushApi.remove(item.id);
  list.value = list.value.filter((x) => x.id !== item.id);
  total.value = Math.max(0, total.value - 1);
  unread.value = await refreshUnreadCount();
  uni.showToast({ title: '已删除', icon: 'none' });
}

async function enableBrowserNotify() {
  const res = await requestBrowserNotifyPermission();
  browserNotifyState.value = res;
  notifyEnabled.value = checkAndroidNotificationEnabled();
  if (res === 'granted') {
    uni.showToast({ title: '已开启浏览器系统通知', icon: 'none' });
  } else {
    uni.showToast({ title: '请在浏览器设置中允许通知权限', icon: 'none' });
  }
}

function openNotifySettings() {
  openSystemNotificationSettings();
}

function openAutostart() {
  openVendorAutostartSettings();
}

async function sendTestPush() {
  if (testing.value) return;
  testing.value = true;
  try {
    const tabType = activeType.value || 'system';
    const presets = {
      share: {
        title: '行程分享推送测试',
        content: '打开示例预览，确认后可将一条测试行程添加到自己的日历。'
      },
      reminder: {
        title: '行程提醒推送测试',
        content: '行程提醒通知通道正常，临近日程将按设定提前准时送达'
      },
      social: {
        title: '好友与授权推送测试',
        content: '好友申请与授权变更通知通道正常，最新状态将实时同步至消息中心'
      },
      system: {
        title: '拾光集实时推送测试',
        content: '消息已通过服务端实时推送并同步存入通知中心，离线也不漏接！'
      }
    };
    const preset = presets[tabType] || presets.system;
    await pushApi.test({
      type: tabType,
      title: preset.title,
      content: preset.content
    });
    uni.showToast({ title: '已发送测试推送', icon: 'none' });
    setTimeout(() => load(true), 260);
  } finally {
    testing.value = false;
  }
}

function onLivePush() {
  load(true);
}

function onWsStatus(e) {
  wsOnline.value = !!(e && e.connected);
}

onLoad((options) => {
  if (options && options.type) {
    activeType.value = options.type;
  }
  uni.$on('notify', onLivePush);
  uni.$on('ws_status', onWsStatus);
});

onShow(() => {
  notifyEnabled.value = checkAndroidNotificationEnabled();
  load(true);
});

onUnload(() => {
  uni.$off('notify', onLivePush);
  uni.$off('ws_status', onWsStatus);
});
</script>

<style scoped>
.status-banner {
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  padding: 26rpx 26rpx 22rpx;
  margin-bottom: 22rpx;
  box-shadow: 6px 6px 0 #000;
}
.status-dot {
  width: 16rpx;
  height: 16rpx;
  border-radius: 0;
  border: 1.5px solid #000;
  background: #f59e0b;
  flex-shrink: 0;
}
.status-dot.online {
  background: #06c755;
}
.status-title {
  font-family: var(--font-display);
  font-size: 30rpx;
  font-weight: 800;
  color: #000;
}
.status-sub {
  margin-top: 4rpx;
  font-size: 23rpx;
  color: #4b5563;
}
.status-actions {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 18rpx;
}
.tab-dot {
  margin-left: 6rpx;
  padding: 0 9rpx;
  min-width: 28rpx;
  height: 28rpx;
  border-radius: 0;
  border: 1.5px solid #000;
  background: #ef4444;
  color: #ffffff;
  font-family: var(--font-display);
  font-size: 18rpx;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18rpx 6rpx 12rpx;
}
.msg-card {
  padding: 22rpx 24rpx;
}
.msg-card.unread {
  border-color: #000;
  background: #ffffff;
}
.msg-head {
  display: flex;
  align-items: flex-start;
  gap: 18rpx;
}
.msg-icon {
  width: 72rpx;
  height: 72rpx;
  border-radius: 0;
  border: 1.5px solid #000;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.ic-green {
  background: #ffffff;
}
.ic-amber {
  background: #ffffff;
}
.ic-sky {
  background: #ffffff;
}
.msg-main {
  flex: 1;
  min-width: 0;
}
.gap-xs {
  gap: 10rpx;
}
.unread-dot {
  width: 12rpx;
  height: 12rpx;
  border-radius: 0;
  background: #06c755;
  flex-shrink: 0;
}
.msg-title {
  font-size: 29rpx;
  font-weight: 700;
  color: #000;
}
.msg-time {
  font-family: var(--font-display);
  font-size: 22rpx;
  color: #4b5563;
  flex-shrink: 0;
  margin-left: 10rpx;
}
.msg-content {
  margin-top: 8rpx;
  font-size: 25rpx;
  color: #4b5563;
  line-height: 1.5;
}
.msg-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 16rpx;
  padding-top: 14rpx;
  border-top: 1px solid rgba(0, 0, 0, 0.12);
  flex-wrap: wrap;
  gap: 12rpx;
}
.channel-tags {
  display: flex;
  gap: 10rpx;
}
.mini-action {
  flex-shrink: 0;
}
.load-more {
  margin: 6rpx 0 40rpx;
  text-align: center;
  font-family: var(--font-display);
  font-weight: 700;
  color: #000;
  font-size: 26rpx;
  padding: 20rpx 0;
  background: #ffffff;
  border: 1.5px solid #000;
  box-shadow: 4px 4px 0 #000;
}
</style>
