<template>
  <view class="splash" @click="skipNow">
    <view class="skip-btn" @click.stop="skipNow">跳过</view>

    <view class="center-stage">
      <view class="emblem-wrap">
        <view class="emblem-halo"></view>
        <image class="emblem-img" src="/static/brand-mark.png" mode="aspectFit" />
      </view>

      <view class="title">拾光集</view>
      <view class="subtitle">AI 智能行程协同 · 轻盈有序的每一天</view>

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
        if (isLogin()) {
          targetRoute = '/pages/index/index';
          targetIsTab = true;
          authChecked = true;
          return;
        }
      }
    }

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
    timer = setTimeout(r, 1350);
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
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  padding: 40rpx;
}
.skip-btn {
  position: absolute;
  top: 72rpx;
  right: 34rpx;
  padding: 10rpx 26rpx;
  border-radius: 0;
  background: #ffffff;
  border: 1.5px solid #000;
  color: #000;
  font-family: var(--font-display);
  font-size: 24rpx;
  font-weight: 700;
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
  width: 184rpx;
  height: 184rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 32rpx;
  background: #ffffff;
  border: 3px solid #000;
  border-radius: 0;
  box-shadow: 6px 6px 0 #000;
  animation: popIn 0.62s cubic-bezier(0.22, 1, 0.36, 1) forwards;
}
.emblem-halo {
  position: absolute;
  inset: -12rpx;
  border-radius: 0;
  border: 2px solid #000;
  background: transparent;
  animation: haloPulse 1.9s ease-out infinite;
}
.emblem-img {
  position: relative;
  z-index: 1;
  width: 164rpx;
  height: 164rpx;
}
.title {
  font-family: var(--font-display);
  font-size: 52rpx;
  font-weight: 800;
  color: #000;
  letter-spacing: 6rpx;
  opacity: 0;
  animation: fadeUp 0.55s ease-out 0.16s forwards;
}
.subtitle {
  margin-top: 14rpx;
  font-size: 25rpx;
  color: #4b5563;
  letter-spacing: 0.6rpx;
  opacity: 0;
  animation: fadeUp 0.55s ease-out 0.28s forwards;
}
.progress-track {
  margin-top: 56rpx;
  width: 220rpx;
  height: 14rpx;
  border-radius: 0;
  background: #ffffff;
  border: 2px solid #000;
  overflow: hidden;
}
.progress-bar {
  height: 100%;
  width: 0%;
  border-radius: 0;
  background: #000;
  animation: fillProgress 1.3s cubic-bezier(0.4, 0, 0.2, 1) forwards;
}
.status-text {
  margin-top: 18rpx;
  font-family: var(--font-display);
  font-size: 23rpx;
  color: #4b5563;
}
.footer {
  position: absolute;
  bottom: 62rpx;
  font-family: var(--font-display);
  font-size: 22rpx;
  color: #4b5563;
  letter-spacing: 2rpx;
}

@keyframes popIn {
  0% {
    opacity: 0;
    transform: scale(0.84) translateY(14rpx);
  }
  100% {
    opacity: 1;
    transform: scale(1) translateY(0);
  }
}
@keyframes haloPulse {
  0% {
    opacity: 0.9;
    transform: scale(0.92);
  }
  100% {
    opacity: 0;
    transform: scale(1.24);
  }
}
@keyframes fadeUp {
  0% {
    opacity: 0;
    transform: translateY(14rpx);
  }
  100% {
    opacity: 1;
    transform: translateY(0);
  }
}
@keyframes fillProgress {
  0% {
    width: 10%;
  }
  100% {
    width: 100%;
  }
}
</style>
