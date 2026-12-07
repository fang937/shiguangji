<template>
  <view class="page">
    <view class="card add-card">
      <view class="title">添加好友</view>
      <view class="row gap mt">
        <input
          v-model="friendId"
          class="input flex-1"
          type="number"
          placeholder="输入好友的用户 ID"
        />
        <view class="btn-primary small" @click="addFriend">申请</view>
      </view>
      <view class="muted mt-s"
        >通过用户 ID 添加，对方同意后即可互相授权查看忙闲</view
      >
    </view>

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
        <view>
          <view class="name">{{ item.nickname }}</view>
          <view class="sub">{{ item.phone }}</view>
        </view>
        <view class="row gap-s">
          <view class="mini ok" @click="accept(item)">同意</view>
          <view class="mini" @click="reject(item)">拒绝</view>
        </view>
      </view>
    </view>

    <view class="card">
      <view class="row-between">
        <text class="title">我的好友</text>
        <text class="tag">{{ friends.length }}</text>
      </view>
      <view v-if="friends.length === 0" class="empty">还没有好友</view>
      <view v-for="item in friends" :key="item.friendId" class="friend-item">
        <view class="avatar">{{ (item.nickname || 'U').slice(0, 1) }}</view>
        <view class="friend-main">
          <view class="name">{{ item.nickname }}</view>
          <view class="sub">{{ item.phone }}</view>
        </view>
        <view class="row gap-s">
          <view class="mini ghost" @click="goGrant(item.friendId)">授权</view>
          <view class="mini ghost" @click="goBusy(item.friendId)">看忙闲</view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { friendApi } from '@/api/friend';
import { requireLogin } from '@/utils/auth';

const friends = ref([]);
const pendingList = ref([]);
const friendId = ref('');

async function load() {
  if (!requireLogin()) return;
  const [list, pending] = await Promise.all([
    friendApi.list(),
    friendApi.pending()
  ]);
  friends.value = list || [];
  pendingList.value = pending || [];
}

async function addFriend() {
  if (!friendId.value) {
    uni.showToast({ title: '请输入好友 ID', icon: 'none' });
    return;
  }
  await friendApi.request(Number(friendId.value));
  uni.showToast({ title: '申请已发送', icon: 'success' });
  friendId.value = '';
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

function goGrant(friendIdValue) {
  uni.navigateTo({ url: `/pages/grant/index?friendId=${friendIdValue}` });
}
function goBusy(friendIdValue) {
  uni.navigateTo({ url: `/pages/grant/busy?userId=${friendIdValue}` });
}

onShow(load);
</script>

<style scoped>
.add-card .mt {
  margin-top: 20rpx;
}
.mt-s {
  margin-top: 12rpx;
}
.input {
  height: 84rpx;
  background: #f7f3ee;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
}
.flex-1 {
  flex: 1;
}
.gap {
  gap: 16rpx;
}
.gap-s {
  gap: 14rpx;
}
.btn-primary.small {
  width: 160rpx;
  padding: 20rpx 0;
  font-size: 28rpx;
}
.pending-item,
.friend-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 22rpx 0;
  border-bottom: 1rpx solid #f1ebe3;
}
.pending-item:last-child,
.friend-item:last-child {
  border-bottom: none;
}
.avatar {
  width: 76rpx;
  height: 76rpx;
  border-radius: 50%;
  background: #fdede8;
  color: #f2664c;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 30rpx;
  margin-right: 18rpx;
}
.friend-main {
  flex: 1;
}
.name {
  font-size: 30rpx;
  font-weight: 500;
}
.mini {
  padding: 10rpx 24rpx;
  border-radius: 999rpx;
  background: #f1ebe3;
  color: #7a7168;
  font-size: 24rpx;
}
.mini.ok {
  background: #f2664c;
  color: #ffffff;
}
.mini.ghost {
  background: #fdede8;
  color: #f2664c;
}
.tag.warn {
  background: #fdf0e2;
  color: #e08a2b;
}
</style>
