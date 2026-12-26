<template>
  <view class="splash" @click="skipNow">
    <view class="orb orb-a"></view>
    <view class="orb orb-b"></view>

    <view class="skip-btn" @click.stop="skipNow">跳过</view>

    <view class="center-stage">
      <view class="emblem-wrap">
        <view class="emblem-ring"></view>
        <view class="emblem">
          <text class="emblem-char">拾</text>
          <view class="sheen"></view>
        </view>
      </view>

      <view class="title">拾 光 集</view>
      <view class="subtitle">AI 智能行程协同 · 学习通与多端日程同步</view>

      <view class="progress-track">
        <view class="progress-bar"></view>
      </view>
      <view class="status-text">{{ statusText }}</view>
    </view>

    <view class="footer">极简高效 · 隐私可控 · 实时送达</view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { onLoad, onUnload } from '@dcloudio/uni-app';
import { authApi } from '@/api/auth';
import { userApi } from '@/api/user';
import {
  clearAuth,
  isAutoLoginEnabled,
  isLogin,
  loadLoginPrefs,
  setToken,
  setUser
} from '@/utils/auth';
import { connectNotify } from '@/utils/socket';
import { initPushClient } from '@/services/push';

const statusText = ref('正在开启你的智感日程...');
let finished = false;
let targetRoute = '/pages/login/index';
let targetIsTab = false;
let authChecked = false;
let timer = null;

async function prepareSession() {
  const prefs = loadLoginPrefs();
  if (isAutoLoginEnabled()) {
    if (isLogin()) {
      statusText.value = '已记住登录态，正在自动进入...';
      try {
        const profile = await userApi.me({
          showError: false,
          silentAuth: true
        });
        if (profile && profile.id) {
          setUser(profile);
          connectNotify();
          initPushClient();
          targetRoute = '/pages/index/index';
          targetIsTab = true;
          authChecked = true;
          return;
        }
      } catch (e) {
        // 如果仍有 token（说明非 401，而是离线/网络慢），仍允许直接进首页
        if (isLogin()) {
          targetRoute = '/pages/index/index';
          targetIsTab = true;
          authChecked = true;
          return;
        }
      }
    }

    // Token 不存在或已过期，但用户开启了记住密码 + 自动登录，静默续签登录态
    if (prefs.rememberPassword && prefs.phone && prefs.password) {
      statusText.value = '正在使用已记住密码自动登录...';
      try {
        const data = await authApi.loginByPassword(
          prefs.phone,
          prefs.password,
          { showError: false, silentAuth: true }
        );
        if (data && data.token) {
          setToken(data.token);
          setUser(data.user);
          connectNotify();
          initPushClient();
          targetRoute = '/pages/index/index';
          targetIsTab = true;
          authChecked = true;
          return;
        }
      } catch (e) {
        clearAuth();
      }
    }
  }
  targetRoute = '/pages/login/index';
  targetIsTab = false;
  authChecked = true;
}

function goNext() {
  if (finished) return;
  finished = true;
  if (timer) {
    clearTimeout(timer);
    timer = null;
  }
  if (targetIsTab) {
    uni.switchTab({
      url: targetRoute,
      fail: () => uni.reLaunch({ url: targetRoute })
    });
  } else {
    uni.reLaunch({ url: targetRoute });
  }
}

async function skipNow() {
  if (!authChecked) {
    await prepareSession();
  }
  goNext();
}

onLoad(() => {
  const minAnim = new Promise((r) => {
    timer = setTimeout(r, 1450);
  });
  Promise.all([prepareSession(), minAnim]).then(() => {
    goNext();
  });
});

onUnload(() => {
  if (timer) {
    clearTimeout(timer);
    timer = null;
  }
});
</script>

<style scoped>
.splash {
  position: relative;
  min-height: 100vh;
  background: linear-gradient(155deg, #0d0d10 0%, #18181c 55%, #232329 100%);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  padding: 40rpx;
}
.orb {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
}
.orb-a {
  width: 480rpx;
  height: 480rpx;
  top: -120rpx;
  right: -110rpx;
  background: radial-gradient(
    circle,
    rgba(251, 191, 36, 0.24) 0%,
    rgba(251, 191, 36, 0) 70%
  );
  animation: orbPulse 2.4s ease-in-out infinite alternate;
}
.orb-b {
  width: 420rpx;
  height: 420rpx;
  bottom: -100rpx;
  left: -100rpx;
  background: radial-gradient(
    circle,
    rgba(217, 119, 6, 0.18) 0%,
    rgba(217, 119, 6, 0) 70%
  );
  animation: orbPulse 2.8s ease-in-out infinite alternate-reverse;
}
.skip-btn {
  position: absolute;
  top: 76rpx;
  right: 36rpx;
  padding: 10rpx 26rpx;
  border-radius: 999rpx;
  background: rgba(255, 255, 255, 0.08);
  border: 1rpx solid rgba(255, 255, 255, 0.18);
  color: rgba(255, 255, 255, 0.78);
  font-size: 24rpx;
  z-index: 5;
}
.center-stage {
  position: relative;
  z-index: 2;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}
.emblem-wrap {
  position: relative;
  width: 164rpx;
  height: 164rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 36rpx;
  animation: popIn 0.72s cubic-bezier(0.22, 1, 0.36, 1) forwards;
}
.emblem-ring {
  position: absolute;
  inset: -14rpx;
  border-radius: 44rpx;
  border: 2rpx solid rgba(251, 191, 36, 0.32);
  animation: ringExpand 1.6s ease-out infinite;
}
.emblem {
  position: relative;
  overflow: hidden;
  width: 148rpx;
  height: 148rpx;
  border-radius: 38rpx;
  background: linear-gradient(140deg, #27272c 0%, #141417 100%);
  border: 2rpx solid rgba(251, 191, 36, 0.65);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 20rpx 56rpx rgba(0, 0, 0, 0.55);
}
.emblem-char {
  font-size: 72rpx;
  font-weight: 700;
  color: #fbbf24;
  letter-spacing: 2rpx;
}
.sheen {
  position: absolute;
  top: -30%;
  left: -80%;
  width: 60%;
  height: 160%;
  background: linear-gradient(
    90deg,
    rgba(255, 255, 255, 0) 0%,
    rgba(251, 191, 36, 0.35) 50%,
    rgba(255, 255, 255, 0) 100%
  );
  transform: rotate(22deg);
  animation: sheenSweep 1.3s ease-in-out 0.25s forwards;
}
.title {
  font-size: 54rpx;
  font-weight: 700;
  color: #ffffff;
  letter-spacing: 8rpx;
  opacity: 0;
  animation: fadeUp 0.6s ease-out 0.22s forwards;
}
.subtitle {
  margin-top: 16rpx;
  font-size: 25rpx;
  color: rgba(255, 255, 255, 0.68);
  letter-spacing: 1rpx;
  opacity: 0;
  animation: fadeUp 0.6s ease-out 0.38s forwards;
}
.progress-track {
  margin-top: 56rpx;
  width: 260rpx;
  height: 6rpx;
  border-radius: 999rpx;
  background: rgba(255, 255, 255, 0.12);
  overflow: hidden;
}
.progress-bar {
  height: 100%;
  width: 0%;
  border-radius: 999rpx;
  background: linear-gradient(90deg, #d97706 0%, #fbbf24 100%);
  animation: fillProgress 1.4s cubic-bezier(0.4, 0, 0.2, 1) forwards;
}
.status-text {
  margin-top: 18rpx;
  font-size: 22rpx;
  color: rgba(251, 191, 36, 0.78);
}
.footer {
  position: absolute;
  bottom: 58rpx;
  font-size: 22rpx;
  color: rgba(255, 255, 255, 0.38);
  letter-spacing: 2rpx;
}

@keyframes popIn {
  0% {
    opacity: 0;
    transform: scale(0.72) translateY(20rpx);
  }
  100% {
    opacity: 1;
    transform: scale(1) translateY(0);
  }
}
@keyframes ringExpand {
  0% {
    opacity: 0.7;
    transform: scale(0.96);
  }
  100% {
    opacity: 0;
    transform: scale(1.22);
  }
}
@keyframes sheenSweep {
  0% {
    left: -80%;
  }
  100% {
    left: 140%;
  }
}
@keyframes fadeUp {
  0% {
    opacity: 0;
    transform: translateY(18rpx);
  }
  100% {
    opacity: 1;
    transform: translateY(0);
  }
}
@keyframes fillProgress {
  0% {
    width: 8%;
  }
  100% {
    width: 100%;
  }
}
@keyframes orbPulse {
  0% {
    transform: scale(0.95);
    opacity: 0.75;
  }
  100% {
    transform: scale(1.08);
    opacity: 1;
  }
}
</style>
