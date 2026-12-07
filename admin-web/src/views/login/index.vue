<template>
  <div class="login-page">
    <div class="login-card">
      <div class="brand">
        <div class="brand-logo">SS</div>
        <div>
          <div class="brand-name">AI 智能行程协同</div>
          <div class="brand-sub">Web 管理后台</div>
        </div>
      </div>

      <el-form :model="form" label-position="top" @submit.prevent>
        <el-form-item label="手机号">
          <el-input
            v-model="form.phone"
            maxlength="11"
            placeholder="管理员手机号"
          />
        </el-form-item>
        <el-form-item label="验证码">
          <div class="code-row">
            <el-input v-model="form.code" maxlength="6" placeholder="验证码" />
            <el-button :loading="sending" @click="sendCode"
              >获取验证码</el-button
            >
          </div>
        </el-form-item>
        <div v-if="devCode" class="dev-tip">演示模式验证码：{{ devCode }}</div>
        <el-button
          type="primary"
          class="login-btn"
          :loading="loading"
          @click="login"
        >
          登录
        </el-button>
      </el-form>

      <div class="tips">默认管理员账号：13800000000</div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import http from '@/utils/request';

const router = useRouter();
const form = ref({ phone: '', code: '' });
const sending = ref(false);
const loading = ref(false);
const devCode = ref('');

async function sendCode() {
  if (!/^1[3-9]\d{9}$/.test(form.value.phone)) {
    ElMessage.warning('请输入正确的手机号');
    return;
  }
  sending.value = true;
  try {
    const data = await http.post('/auth/send-code', {
      phone: form.value.phone
    });
    if (data && data.devCode) {
      devCode.value = data.devCode;
      form.value.code = data.devCode;
    } else {
      ElMessage.success('验证码已发送');
    }
  } finally {
    sending.value = false;
  }
}

async function login() {
  if (!form.value.phone || !form.value.code) {
    ElMessage.warning('请输入手机号和验证码');
    return;
  }
  loading.value = true;
  try {
    const data = await http.post('/auth/login', form.value);
    localStorage.setItem('satoken', data.token);
    localStorage.setItem('admin_user', JSON.stringify(data.user || {}));
    if (data.user && data.user.role !== 1) {
      ElMessage.warning('当前账号不是管理员，后台功能将受限');
    }
    router.replace('/dashboard');
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #07c160 0%, #38d48a 45%, #e8f8f0 100%);
}
.login-card {
  width: 400px;
  background: #ffffff;
  border-radius: 18px;
  padding: 36px 34px;
  box-shadow: 0 18px 50px rgba(7, 193, 96, 0.2);
}
.brand {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 28px;
}
.brand-logo {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  background: linear-gradient(135deg, #07c160 0%, #38d48a 100%);
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
}
.brand-name {
  font-size: 18px;
  font-weight: 700;
  color: #191919;
}
.brand-sub {
  font-size: 12px;
  color: #7f7f7f;
}
.code-row {
  display: flex;
  gap: 10px;
  width: 100%;
}
.login-btn {
  width: 100%;
  margin-top: 8px;
}
.dev-tip {
  background: #e8f8f0;
  color: #06ad56;
  border-radius: 8px;
  padding: 8px 12px;
  font-size: 13px;
  margin-bottom: 12px;
}
.tips {
  margin-top: 18px;
  text-align: center;
  color: #b2b2b2;
  font-size: 12px;
}
</style>
