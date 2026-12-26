<template>
  <view class="login">
    <view class="hero">
      <view class="hero-orb orb-1"></view>
      <view class="hero-orb orb-2"></view>
      <view class="brand">
        <view class="brand-logo">拾</view>
        <view class="brand-name">拾光集</view>
        <view class="brand-desc">AI 智能行程协同 · 推送提醒 · 好友忙闲共享</view>
      </view>
    </view>

    <view class="panel">
      <view class="panel-title">手机号登录 / 注册</view>
      <view class="panel-sub">未注册手机号验证后将自动为您创建账号</view>

      <view class="field">
        <text class="label">手机号</text>
        <input
          v-model="phone"
          class="input"
          type="number"
          maxlength="11"
          placeholder="请输入 11 位手机号"
        />
      </view>

      <view class="field">
        <text class="label">验证码</text>
        <view class="code-row">
          <input
            v-model="code"
            class="input flex-1"
            type="number"
            maxlength="6"
            placeholder="6 位验证码"
          />
          <view
            class="code-btn"
            :class="{ disabled: sending }"
            @click="sendCode"
          >
            {{ sending ? '发送中' : '获取验证码' }}
          </view>
        </view>
      </view>

      <view v-if="devCode" class="dev-tip">
        演示验证码：<text class="dev-code">{{ devCode }}</text> 已自动填入
      </view>

      <view class="btn-primary submit-btn" @click="login">
        {{ loading ? '登录中...' : '立即进入拾光集' }}
      </view>
    </view>

    <view class="feature-pills">
      <text class="f-pill">AI 自动排程</text>
      <text class="f-pill">通讯录找好友</text>
      <text class="f-pill">实时消息推送</text>
    </view>

    <view class="footer">登录即表示同意《用户协议》与《隐私政策》</view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { authApi } from '@/api/auth';
import { setToken, setUser } from '@/utils/auth';
import { connectNotify } from '@/utils/socket';
import { initPushClient } from '@/services/push';

const phone = ref('');
const code = ref('');
const sending = ref(false);
const loading = ref(false);
const devCode = ref('');

async function sendCode() {
  if (!/^1[3-9]\d{9}$/.test(phone.value)) {
    uni.showToast({ title: '请输入正确的手机号', icon: 'none' });
    return;
  }
  sending.value = true;
  try {
    const data = await authApi.sendCode(phone.value);
    if (data && data.devCode) {
      devCode.value = data.devCode;
      code.value = data.devCode;
    } else {
      uni.showToast({ title: '验证码已发送', icon: 'none' });
    }
  } finally {
    sending.value = false;
  }
}

async function login() {
  if (!/^1[3-9]\d{9}$/.test(phone.value)) {
    uni.showToast({ title: '请输入正确的手机号', icon: 'none' });
    return;
  }
  if (!code.value || code.value.length < 4) {
    uni.showToast({ title: '请输入验证码', icon: 'none' });
    return;
  }
  loading.value = true;
  try {
    const data = await authApi.login(phone.value, code.value);
    setToken(data.token);
    setUser(data.user);
    connectNotify();
    initPushClient();
    uni.reLaunch({ url: '/pages/index/index' });
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped>
.login {
  min-height: 100vh;
  background: #f7f7f8;
  display: flex;
  flex-direction: column;
}
.hero {
  position: relative;
  overflow: hidden;
  background: linear-gradient(145deg, #111113 0%, #1c1c20 55%, #27272c 100%);
  padding: 120rpx 44rpx 120rpx;
  border-radius: 0 0 44rpx 44rpx;
}
.hero-orb {
  position: absolute;
  border-radius: 50%;
}
.orb-1 {
  width: 320rpx;
  height: 320rpx;
  right: -70rpx;
  top: -60rpx;
  background: radial-gradient(circle, rgba(245, 158, 11, 0.28) 0%, rgba(245, 158, 11, 0) 70%);
}
.orb-2 {
  width: 220rpx;
  height: 220rpx;
  left: -50rpx;
  bottom: -10rpx;
  background: radial-gradient(circle, rgba(251, 191, 36, 0.16) 0%, rgba(251, 191, 36, 0) 70%);
}
.brand {
  position: relative;
  z-index: 1;
}
.brand-logo {
  width: 104rpx;
  height: 104rpx;
  border-radius: 28rpx;
  background: linear-gradient(135deg, #27272a 0%, #18181b 100%);
  border: 2rpx solid rgba(251, 191, 36, 0.55);
  color: #fbbf24;
  font-size: 48rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 26rpx;
  box-shadow: 0 10rpx 28rpx rgba(0, 0, 0, 0.35);
}
.brand-name {
  font-size: 50rpx;
  font-weight: 700;
  color: #ffffff;
  letter-spacing: 3rpx;
}
.brand-desc {
  margin-top: 12rpx;
  font-size: 25rpx;
  color: rgba(255, 255, 255, 0.72);
}
.panel {
  position: relative;
  z-index: 2;
  margin: -68rpx 32rpx 0;
  background: #ffffff;
  border: 1rpx solid #e6e6ea;
  border-radius: 28rpx;
  padding: 40rpx 34rpx 36rpx;
  box-shadow: 0 18rpx 44rpx rgba(24, 24, 27, 0.08);
}
.panel-title {
  font-size: 34rpx;
  font-weight: 700;
  color: #18181b;
}
.panel-sub {
  margin: 8rpx 0 36rpx;
  font-size: 24rpx;
  color: #9a9aa3;
}
.code-row {
  display: flex;
  align-items: center;
  gap: 16rpx;
}
.code-btn {
  width: 210rpx;
  height: 86rpx;
  border-radius: 16rpx;
  background: #fffbeb;
  border: 1rpx solid #fde68a;
  color: #b45309;
  font-size: 26rpx;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.code-btn.disabled {
  opacity: 0.6;
}
.dev-tip {
  font-size: 24rpx;
  color: #059669;
  background: #ecfdf5;
  border: 1rpx solid #a7f3d0;
  border-radius: 14rpx;
  padding: 16rpx 20rpx;
  margin-bottom: 24rpx;
}
.dev-code {
  font-weight: 700;
  letter-spacing: 3rpx;
}
.submit-btn {
  margin-top: 8rpx;
  height: 92rpx;
}
.feature-pills {
  display: flex;
  justify-content: center;
  gap: 16rpx;
  margin-top: 36rpx;
  padding: 0 32rpx;
}
.f-pill {
  padding: 8rpx 20rpx;
  border-radius: 999rpx;
  background: #ffffff;
  border: 1rpx solid #e4e4e7;
  font-size: 22rpx;
  color: #52525b;
}
.footer {
  margin: auto 0 48rpx;
  padding-top: 36rpx;
  text-align: center;
  font-size: 22rpx;
  color: #a1a1aa;
}
</style>
