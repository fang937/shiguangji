<template>
  <view class="login">
    <view class="brand">
      <view class="brand-logo">智</view>
      <view class="brand-name">智能行程</view>
      <view class="brand-desc">通知自动成待办 · AI 排程 · 好友协同</view>
    </view>

    <view class="panel">
      <view class="panel-title">登录 / 注册</view>
      <view class="panel-sub">未注册手机号将自动创建账号</view>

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

      <view class="btn-primary" @click="login">
        {{ loading ? '登录中...' : '登录 / 注册' }}
      </view>
    </view>

    <view class="footer">登录即表示同意《用户协议》与《隐私政策》</view>
  </view>
</template>

<script setup>
import { ref } from 'vue';
import { authApi } from '@/api/auth';
import { setToken, setUser } from '@/utils/auth';
import { connectNotify } from '@/utils/socket';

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
    uni.reLaunch({ url: '/pages/index/index' });
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped>
.login {
  min-height: 100vh;
  background: linear-gradient(165deg, #fff2ea 0%, #fbf7f2 38%, #f7f3ee 100%);
  padding: 0 40rpx;
  display: flex;
  flex-direction: column;
}
.brand {
  padding: 140rpx 0 72rpx;
}
.brand-logo {
  width: 104rpx;
  height: 104rpx;
  border-radius: 24rpx;
  background: linear-gradient(135deg, #f2664c 0%, #e9a23b 100%);
  color: #ffffff;
  font-size: 48rpx;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 32rpx;
}
.brand-name {
  font-size: 48rpx;
  font-weight: 600;
  color: #2b2622;
  letter-spacing: 1rpx;
}
.brand-desc {
  margin-top: 12rpx;
  font-size: 26rpx;
  color: #a79c90;
}
.panel {
  background: #ffffff;
  border: 1rpx solid #efe7dd;
  border-radius: 20rpx;
  padding: 36rpx 32rpx 32rpx;
}
.panel-title {
  font-size: 34rpx;
  font-weight: 600;
  color: #2b2622;
}
.panel-sub {
  margin: 8rpx 0 40rpx;
  font-size: 24rpx;
  color: #a79c90;
}
.field {
  margin-bottom: 28rpx;
}
.label {
  display: block;
  font-size: 26rpx;
  color: #7a7168;
  margin-bottom: 12rpx;
}
.input {
  height: 92rpx;
  background: #f7f3ee;
  border-radius: 12rpx;
  padding: 0 24rpx;
  font-size: 30rpx;
}
.code-row {
  display: flex;
  align-items: center;
}
.flex-1 {
  flex: 1;
}
.code-btn {
  width: 200rpx;
  height: 92rpx;
  line-height: 92rpx;
  margin-left: 16rpx;
  text-align: center;
  border-radius: 12rpx;
  background: #fdede8;
  color: #f2664c;
  font-size: 26rpx;
}
.code-btn.disabled {
  opacity: 0.6;
}
.dev-tip {
  font-size: 24rpx;
  color: #2e9e6b;
  background: #e8f6ee;
  border-radius: 10rpx;
  padding: 16rpx 20rpx;
  margin-bottom: 24rpx;
}
.dev-code {
  font-weight: 600;
  letter-spacing: 3rpx;
}
.btn-primary {
  margin-top: 12rpx;
}
.footer {
  margin: auto 0 48rpx;
  text-align: center;
  font-size: 22rpx;
  color: #c4baae;
}
</style>
