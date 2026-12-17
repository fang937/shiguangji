<template>
  <view class="page mine-page">
    <view class="profile">
      <view class="avatar">{{ (user.nickname || 'U').slice(0, 1) }}</view>
      <view class="profile-main">
        <view class="name">{{ user.nickname || '未设置昵称' }}</view>
        <view class="phone">ID：{{ user.id || '-' }}</view>
        <view class="phone">{{ maskPhone(user.phone) }}</view>
      </view>
      <text class="tag info">{{
        user.role === 1 ? '管理员' : '普通用户'
      }}</text>
    </view>

    <view class="section-head">
      <text class="section-name">通知与隐私</text>
    </view>
    <view class="card group">
      <view class="cell">
        <view class="cell-main">
          <view class="cell-title">通知抓取监听</view>
          <view class="cell-desc">默认不读取任何应用，需逐一授权</view>
        </view>
        <switch :checked="listening" color="#f2664c" @change="toggleListen" />
      </view>
      <view class="cell" @click="go('/pages/capture/index')">
        <view class="cell-main">
          <view class="cell-title">抓取授权与记录</view>
          <view class="cell-desc">应用级开关、留痕查看与一键清空</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/calendar/index')">
        <view class="cell-main">
          <view class="cell-title">系统日历同步</view>
          <view class="cell-desc">与手机日历双向同步</view>
        </view>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">免打扰</text>
    </view>
    <view class="card group">
      <view class="cell quiet-cell">
        <view class="cell-main">
          <view class="cell-title">免打扰时段</view>
          <view class="cell-desc">该时段内的提醒将顺延到结束后</view>
        </view>
        <view class="quiet-times">
          <picker
            mode="time"
            :value="quietStart"
            @change="onQuietStartChange"
          >
            <view class="time-pill">{{ quietStart || '开始' }}</view>
          </picker>
          <text class="quiet-dash">—</text>
          <picker
            mode="time"
            :value="quietEnd"
            @change="onQuietEndChange"
          >
            <view class="time-pill">{{ quietEnd || '结束' }}</view>
          </picker>
        </view>
      </view>
      <view class="cell quiet-switch-cell">
        <view class="cell-main">
          <view class="cell-title">免打扰设置</view>
          <view class="cell-desc">{{
            quietEnabled
              ? '已开启，时段内提醒顺延到结束后'
              : '已关闭，所有提醒正常推送'
          }}</view>
        </view>
        <switch
          :checked="quietEnabled"
          color="#f2664c"
          @change="onQuietSwitch"
        />
      </view>
    </view>

    <view class="section-head">
      <text class="section-name">好友与协同</text>
    </view>
    <view class="card group">
      <view class="cell" @click="go('/pages/grant/index')">
        <view class="cell-main">
          <view class="cell-title">授权管理</view>
          <view class="cell-desc">两级授权、临时共享与撤回</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/share/create')">
        <view class="cell-main">
          <view class="cell-title">分享我的行程</view>
          <view class="cell-desc">生成单向复制链接</view>
        </view>
        <text class="chevron">›</text>
      </view>
      <view class="cell" @click="go('/pages/todo/parse')">
        <view class="cell-main">
          <view class="cell-title">AI 解析待办</view>
          <view class="cell-desc">粘贴文本或语音快速建待办</view>
        </view>
        <text class="chevron">›</text>
      </view>
    </view>

    <view class="logout" @click="logout">退出登录</view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { userApi } from '@/api/user';
import { clearAuth, getUser, setUser } from '@/utils/auth';
import { closeNotify } from '@/utils/socket';
import { isRunning, startCapture, stopCapture } from '@/services/capture';
import { clearLocalData } from '@/services/localdb';

const user = ref(getUser() || {});
const quietStart = ref('23:00');
const quietEnd = ref('07:00');
const quietEnabled = ref(false);
const listening = ref(false);

function maskPhone(phone) {
  if (!phone || phone.length !== 11) return phone || '';
  return `${phone.slice(0, 3)}****${phone.slice(7)}`;
}

async function load() {
  const profile = await userApi.me();
  user.value = profile;
  setUser(profile);
  quietStart.value = profile.quietStart
    ? String(profile.quietStart).slice(0, 5)
    : '';
  quietEnd.value = profile.quietEnd ? String(profile.quietEnd).slice(0, 5) : '';
  quietEnabled.value = !!(profile.quietStart && profile.quietEnd);
  listening.value = isRunning();
}

/** 保存免打扰时段（免打扰开启时修改时间即时保存） */
async function persistQuiet() {
  if (!quietStart.value || !quietEnd.value) return;
  const updated = await userApi.update({
    quietStart: `${quietStart.value}:00`,
    quietEnd: `${quietEnd.value}:00`
  });
  user.value = updated;
  setUser(updated);
}

async function onQuietStartChange(e) {
  quietStart.value = e.detail.value;
  if (quietEnabled.value) {
    await persistQuiet();
    uni.showToast({ title: '已保存', icon: 'none' });
  }
}

async function onQuietEndChange(e) {
  quietEnd.value = e.detail.value;
  if (quietEnabled.value) {
    await persistQuiet();
    uni.showToast({ title: '已保存', icon: 'none' });
  }
}

/** 免打扰设置开关：开=开启免打扰并保存时段；关=关闭免打扰并清空时段 */
async function onQuietSwitch(e) {
  const on = !!e.detail.value;
  if (on) {
    if (!quietStart.value) quietStart.value = '23:00';
    if (!quietEnd.value) quietEnd.value = '07:00';
    await persistQuiet();
    quietEnabled.value = true;
    uni.showToast({ title: '已开启免打扰', icon: 'success' });
  } else {
    const updated = await userApi.update({ clearQuiet: true });
    user.value = updated;
    setUser(updated);
    quietStart.value = '';
    quietEnd.value = '';
    quietEnabled.value = false;
    uni.showToast({ title: '已关闭免打扰', icon: 'success' });
  }
}

function toggleListen(e) {
  if (e.detail.value) {
    startCapture();
    listening.value = true;
    uni.showToast({ title: '已开启监听', icon: 'none' });
  } else {
    stopCapture();
    listening.value = false;
    uni.showToast({ title: '已关闭监听', icon: 'none' });
  }
}

function go(url) {
  uni.navigateTo({ url });
}

async function logout() {
  const res = await uni.showModal({
    title: '退出登录',
    content: '确定退出当前账号？'
  });
  if (!res.confirm) return;
  await userApi.logout().catch(() => {});
  closeNotify();
  await clearLocalData();
  clearAuth();
  uni.reLaunch({ url: '/pages/login/index' });
}

onShow(load);
</script>

<style scoped>
.mine-page {
  padding-top: 20rpx;
}
.profile {
  display: flex;
  align-items: center;
  padding: 16rpx 8rpx 32rpx;
}
.avatar {
  width: 104rpx;
  height: 104rpx;
  border-radius: 50%;
  background: #f2664c;
  color: #ffffff;
  font-size: 40rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 24rpx;
}
.profile-main {
  flex: 1;
}
.name {
  font-size: 36rpx;
  font-weight: 600;
  color: #2b2622;
}
.phone {
  margin-top: 6rpx;
  font-size: 24rpx;
  color: #a79c90;
}
.section-head {
  padding: 24rpx 8rpx 12rpx;
}
.section-name {
  font-size: 26rpx;
  color: #a79c90;
}
.group {
  padding: 0 28rpx;
}
.quiet-cell {
  align-items: flex-start;
}
.quiet-switch-cell {
  align-items: center;
}
.quiet-times {
  display: flex;
  align-items: center;
  gap: 8rpx;
  margin-top: 6rpx;
}
.time-pill {
  height: 64rpx;
  line-height: 64rpx;
  padding: 0 20rpx;
  background: #f7f3ee;
  border-radius: 10rpx;
  font-size: 24rpx;
  color: #2b2622;
}
.quiet-dash {
  color: #cbbfb2;
  font-size: 24rpx;
}
.logout {
  margin: 40rpx 0 60rpx;
  text-align: center;
  padding: 26rpx 0;
  background: #ffffff;
  border: 1rpx solid #efe7dd;
  border-radius: 16rpx;
  color: #d9483b;
  font-size: 30rpx;
}
</style>
