<template>
  <view class="page friend-page">
    <view v-if="pickMode" class="card pick-banner">
      <view class="row-between">
        <text class="title pick-title">选择要发送的好友</text>
        <text class="cancel-link" @click="cancelPick">取消</text>
      </view>
      <view class="pick-sub">
        点击好友右侧「发送」，行程链接将实时推送至对方消息中心
      </view>
    </view>

    <template v-else>
      <view class="card add-card">
        <view class="row-between">
          <text class="title">添加好友</text>
          <view class="my-id-pill" @click="copyMyId">
            我的 ID：{{ me.id || '-' }} · 复制
          </view>
        </view>
        <view class="add-row mt">
          <input
            v-model="friendInput"
            class="input flex-1"
            type="text"
            placeholder="输入用户 ID 或手机号"
          />
          <view class="btn-primary add-btn" @click="addFriend">申请</view>
        </view>
        <view class="muted mt-s">
          支持用户 ID 或手机号添加，同意后即可互相授权查看忙闲
        </view>
      </view>

      <view class="contacts-entry" @click="goContacts">
        <view class="contacts-entry-icon">
          <view class="li-icon li-contacts"></view>
        </view>
        <view class="contacts-entry-main">
          <view class="contacts-entry-title">从手机通讯录发现好友</view>
          <view class="contacts-entry-desc">
            读取联系人匹配已注册好友
          </view>
        </view>
        <view class="contacts-entry-go">去添加 ›</view>
      </view>

      <view v-if="receivedShares.length > 0" class="card share-inbox-card">
        <view class="row-between">
          <view class="row gap-s">
            <text class="title">好友发来的行程</text>
            <text v-if="unreadShareCount > 0" class="badge-dot">
              {{ unreadShareCount }}
            </text>
          </view>
          <text class="btn-text" @click="goMessageCenter">消息中心</text>
        </view>
        <view
          v-for="msg in receivedShares"
          :key="msg.id"
          class="share-msg-row"
        >
          <view class="share-msg-main">
            <view class="row gap-xs">
              <view v-if="msg.isRead === 0" class="unread-dot"></view>
              <text class="share-msg-title">{{ msg.title }}</text>
            </view>
            <view class="share-msg-desc">{{ msg.content }}</view>
            <view class="share-msg-time">{{ formatTime(msg.createTime) }}</view>
          </view>
          <view class="mini ok" @click="openShareMessage(msg)">查看导入</view>
        </view>
      </view>
    </template>

    <view v-if="pendingList.length > 0" class="card">
      <view class="row-between">
        <text class="title">待处理申请</text>
        <text class="tag warn">{{ pendingList.length }}</text>
      </view>
      <view
        v-for="item in pendingList"
        :key="item.friendshipId"
        class="pending-item"
      >
        <view class="avatar soft">
          {{ (item.nickname || '友').slice(0, 1) }}
        </view>
        <view class="friend-main">
          <view class="name">{{ item.nickname }}</view>
          <view class="sub">{{ item.phone }}</view>
        </view>
        <view class="row gap-s">
          <view class="mini ok" @click="accept(item)">同意</view>
          <view class="mini" @click="reject(item)">拒绝</view>
        </view>
      </view>
    </view>

    <view v-if="sentList.length > 0" class="card">
      <view class="row-between">
        <text class="title">我发出的申请</text>
        <text class="tag">{{ sentList.length }}</text>
      </view>
      <view
        v-for="item in sentList"
        :key="item.friendshipId"
        class="pending-item"
      >
        <view class="avatar soft">
          {{ (item.nickname || '友').slice(0, 1) }}
        </view>
        <view class="friend-main">
          <view class="name">{{ item.nickname }}</view>
          <view class="sub">{{ item.phone }}</view>
        </view>
        <text class="tag" :class="item.status === 2 ? 'danger' : 'warn'">
          {{ item.status === 2 ? '已被拒绝' : '等待处理' }}
        </text>
      </view>
    </view>

    <view class="card">
      <view class="row-between">
        <text class="title">我的好友</text>
        <text class="tag info">{{ friends.length }}</text>
      </view>
      <view v-if="friends.length === 0" class="empty">
        还没有好友，试试从通讯录添加或输入 ID / 手机号
      </view>
      <view v-for="(item, idx) in friends" :key="item.friendId" class="friend-item">
        <view class="avatar" :class="avatarTone(idx)">{{ (item.nickname || 'U').slice(0, 1) }}</view>
        <view class="friend-main">
          <view class="name">{{ item.nickname }}</view>
          <view class="sub">{{ item.phone }}</view>
        </view>
        <view class="row gap-xs">
          <view v-if="pickMode" class="mini ok" @click="send(item)">发送</view>
          <template v-else>
            <view class="mini ghost" @click="goGrant(item.friendId)">授权</view>
            <view class="mini ghost" @click="goBusy(item.friendId)">看忙闲</view>
            <view class="mini danger" @click="removeFriend(item)">删除</view>
          </template>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue';
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app';
import { friendApi } from '@/api/friend';
import { shareApi } from '@/api/share';
import { userApi } from '@/api/user';
import { pushApi } from '@/api/push';
import { openPushTarget, refreshUnreadCount } from '@/services/push';
import { getUser, requireLogin } from '@/utils/auth';
import { formatTime } from '@/utils/format';

const friends = ref([]);
const pendingList = ref([]);
const sentList = ref([]);
const receivedShares = ref([]);
const friendInput = ref('');
const me = ref(getUser() || {});
const pickMode = ref(false);
const shareCode = ref('');

const unreadShareCount = computed(
  () => receivedShares.value.filter((x) => x.isRead === 0).length
);

function avatarTone(idx) {
  const tones = ['tone-green', 'tone-sky', 'tone-teal', 'tone-blue'];
  return tones[idx % tones.length];
}

async function load() {
  if (!requireLogin()) return;
  const [list, pending, sent, profile, sharePage] = await Promise.all([
    friendApi.list(),
    friendApi.pending(),
    friendApi.sent(),
    userApi.me().catch(() => null),
    pushApi.messages({ type: 'share', current: 1, size: 8 }).catch(() => null)
  ]);
  friends.value = list || [];
  pendingList.value = pending || [];
  sentList.value = sent || [];
  receivedShares.value = (sharePage && sharePage.records) || [];
  if (profile) me.value = profile;
  refreshUnreadCount();
}

function copyMyId() {
  if (!me.value.id) return;
  uni.setClipboardData({
    data: String(me.value.id),
    success: () => uni.showToast({ title: '已复制我的 ID', icon: 'success' })
  });
}

async function addFriend() {
  const raw = String(friendInput.value || '').trim();
  if (!raw) {
    uni.showToast({ title: '请输入好友 ID 或手机号', icon: 'none' });
    return;
  }
  const digits = raw.replace(/\D/g, '');
  if (/^1[3-9]\d{9}$/.test(digits)) {
    await friendApi.requestByPhone(digits);
  } else if (/^\d+$/.test(raw)) {
    await friendApi.request(Number(raw));
  } else {
    uni.showToast({ title: '请输入正确的用户 ID 或 11 位手机号', icon: 'none' });
    return;
  }
  uni.showToast({ title: '申请已发送', icon: 'success' });
  friendInput.value = '';
  load();
}

async function accept(item) {
  await friendApi.accept(item.friendshipId);
  uni.showToast({ title: '已同意', icon: 'success' });
  load();
}

async function reject(item) {
  await friendApi.reject(item.friendshipId);
  uni.showToast({ title: '已拒绝', icon: 'none' });
  load();
}

function goContacts() {
  uni.navigateTo({ url: '/pages/friend/contacts' });
}

function goMessageCenter() {
  uni.navigateTo({ url: '/pages/message/index?type=share' });
}

function openShareMessage(msg) {
  openPushTarget(msg);
}

function goGrant(friendIdValue) {
  uni.navigateTo({ url: `/pages/grant/index?friendId=${friendIdValue}` });
}
function goBusy(friendIdValue) {
  uni.navigateTo({ url: `/pages/grant/busy?userId=${friendIdValue}` });
}

async function removeFriend(item) {
  const res = await uni.showModal({
    title: '删除好友',
    content: `确定删除好友「${item.nickname || '对方'}」？删除后互相不可查看忙闲与授权`
  });
  if (!res.confirm) return;
  await friendApi.remove(item.friendshipId || item.id);
  uni.showToast({ title: '已删除好友', icon: 'none' });
  load();
}

async function send(item) {
  await shareApi.send(shareCode.value, item.friendId);
  uni.removeStorageSync('share_pick_link');
  pickMode.value = false;
  shareCode.value = '';
  uni.showModal({
    title: '发送成功',
    content: `已推送给「${item.nickname || '好友'}」，对方可在「好友页 - 好友发来的行程」或「消息中心」直接查看并一键导入。`,
    showCancel: false,
    confirmText: '知道了'
  });
}

function cancelPick() {
  uni.removeStorageSync('share_pick_link');
  pickMode.value = false;
  shareCode.value = '';
}

function onLivePush() {
  load();
}

onLoad((options) => {
  if (options && options.pick && options.code) {
    pickMode.value = true;
    shareCode.value = decodeURIComponent(options.code);
  }
  uni.$on('notify', onLivePush);
});

onShow(() => {
  const pendingLink = uni.getStorageSync('share_pick_link');
  if (pendingLink) {
    pickMode.value = true;
    shareCode.value = pendingLink;
  }
  load();
});

onUnload(() => {
  uni.$off('notify', onLivePush);
});
</script>

<style scoped>
.pick-banner {
  background: #e8f9ef;
  border: 1rpx solid #c3f0d5;
}
.pick-title {
  color: #046c30;
}
.pick-sub {
  margin-top: 8rpx;
  font-size: 24rpx;
  color: #049c42;
}
.cancel-link {
  font-size: 25rpx;
  color: #049c42;
  padding: 6rpx 18rpx;
  border-radius: 999rpx;
  background: #ffffff;
  border: 1rpx solid #c3f0d5;
  font-weight: 600;
}
.my-id-pill {
  padding: 8rpx 18rpx;
  border-radius: 999rpx;
  background: #e8f9ef;
  border: 1rpx solid #c3f0d5;
  color: #049c42;
  font-size: 22rpx;
  font-weight: 600;
}
.add-row {
  display: flex;
  align-items: center;
  gap: 14rpx;
}
.add-btn {
  width: 144rpx;
  height: 86rpx;
  padding: 0;
  font-size: 28rpx;
  flex-shrink: 0;
}
.contacts-entry {
  display: flex;
  align-items: center;
  gap: 18rpx;
  background: #ffffff;
  border: 1rpx solid #c3f0d5;
  border-radius: 24rpx;
  padding: 22rpx 24rpx;
  margin-bottom: 20rpx;
}
.contacts-entry-icon {
  width: 78rpx;
  height: 78rpx;
  border-radius: 50%;
  background: #e8f9ef;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.contacts-entry-main {
  flex: 1;
  min-width: 0;
}
.contacts-entry-title {
  font-size: 30rpx;
  font-weight: 600;
  color: #191f28;
}
.contacts-entry-desc {
  margin-top: 4rpx;
  font-size: 23rpx;
  color: #6b7280;
}
.contacts-entry-go {
  font-size: 25rpx;
  font-weight: 600;
  color: #049c42;
  flex-shrink: 0;
}
.share-inbox-card {
  border-color: #c3f0d5;
  background: #f8fdf9;
}
.share-msg-row {
  display: flex;
  align-items: center;
  gap: 16rpx;
  padding: 18rpx 0;
  border-bottom: 1rpx solid #e8f5ee;
}
.share-msg-row:last-child {
  border-bottom: none;
  padding-bottom: 4rpx;
}
.share-msg-main {
  flex: 1;
  min-width: 0;
}
.share-msg-title {
  font-size: 28rpx;
  font-weight: 600;
  color: #191f28;
}
.share-msg-desc {
  margin-top: 4rpx;
  font-size: 24rpx;
  color: #5c6470;
  line-height: 1.45;
}
.share-msg-time {
  margin-top: 6rpx;
  font-size: 22rpx;
  color: #9aa1ab;
}
.unread-dot {
  width: 12rpx;
  height: 12rpx;
  border-radius: 50%;
  background: #06c755;
  flex-shrink: 0;
}
.gap-xs {
  gap: 10rpx;
}
.pending-item,
.friend-item {
  display: flex;
  align-items: center;
  padding: 20rpx 0;
  border-bottom: 1rpx solid #eff1f4;
}
.pending-item:last-child,
.friend-item:last-child {
  border-bottom: none;
}
.avatar {
  width: 78rpx;
  height: 78rpx;
  border-radius: 50%;
  background: #e8f9ef;
  color: #049c42;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 30rpx;
  font-weight: 700;
  margin-right: 18rpx;
  flex-shrink: 0;
}
.avatar.tone-sky {
  background: #e0f2fe;
  color: #0284c7;
}
.avatar.tone-teal {
  background: #ccfbf1;
  color: #0f766e;
}
.avatar.tone-blue {
  background: #dbeafe;
  color: #2563eb;
}
.avatar.soft {
  background: #fff8e6;
  color: #b45309;
}
.friend-main {
  flex: 1;
  min-width: 0;
}
.name {
  font-size: 30rpx;
  font-weight: 600;
  color: #191f28;
}
.mini {
  padding: 9rpx 20rpx;
  border-radius: 999rpx;
  background: #f2f4f7;
  color: #5c6470;
  font-size: 24rpx;
  font-weight: 500;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.mini.ok {
  background: #06c755;
  color: #ffffff;
  font-weight: 600;
}
.mini.ghost {
  background: #e8f9ef;
  color: #049c42;
  border: 1rpx solid #c3f0d5;
}
.mini.danger {
  background: #fef2f2;
  color: #ef4444;
}
</style>
