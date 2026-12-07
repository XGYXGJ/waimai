<template>
  <div class="login-wrap">
    <div class="login-card">
      <div class="login-brand">
        <div class="brand-icon brand-icon--svg" v-html="brandLogoSvg" aria-hidden="true"></div>
        <h2>小饿平台管理后台</h2>
        <p class="subtitle">使用管理员账号登录运营控制台</p>
      </div>

      <el-form @submit.prevent="login">
        <el-form-item>
          <el-input v-model="phone" size="large" placeholder="请输入管理员手机号" clearable />
        </el-form-item>
        <el-form-item>
          <el-input
            v-model="password"
            size="large"
            placeholder="请输入密码"
            type="password"
            show-password
            @keyup.enter="login"
          />
        </el-form-item>
        <div class="remember-row">
          <el-checkbox v-model="remember">30 天免登录</el-checkbox>
        </div>
        <el-button type="primary" size="large" class="submit-btn" @click="login">登录</el-button>
      </el-form>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { Odometer } from '@element-plus/icons-vue';
import { setAuth, buildBrandLogoSvg } from '@waimai/shared';
import { apiLogin } from '@/api';

const brandLogoSvg = buildBrandLogoSvg('admin', 64);

const router = useRouter();
const phone = ref('');
const password = ref('');
const remember = ref(false);

async function login() {
  try {
    const res = await apiLogin(phone.value, password.value, remember.value);
    setAuth(res.accessToken, res.refreshToken);
    ElMessage.success('登录成功');
    router.replace('/');
  } catch (e: any) {
    ElMessage.error(e.message);
  }
}
</script>

<style scoped>
.login-wrap {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background:
    radial-gradient(640px circle at 18% 15%, rgba(0, 122, 255, 0.13), transparent 55%),
    radial-gradient(520px circle at 84% 82%, rgba(88, 86, 214, 0.1), transparent 55%),
    var(--app-bg-page);
}

.login-card {
  width: 100%;
  max-width: 400px;
  padding: 36px 32px 32px;
  border-radius: 22px;
  background: rgba(255, 255, 255, 0.88);
  backdrop-filter: saturate(180%) blur(24px);
  -webkit-backdrop-filter: saturate(180%) blur(24px);
  border: 1px solid var(--app-separator);
  box-shadow: var(--app-shadow-float);
}

.login-brand {
  text-align: center;
  margin-bottom: 26px;
}

.brand-icon {
  width: 56px;
  height: 56px;
  margin: 0 auto 14px;
  border-radius: 16px;
  background: linear-gradient(145deg, #2c95ff, #007aff);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 8px 20px rgba(0, 122, 255, 0.28);
}

h2 {
  margin: 0;
  font-size: 22px;
  font-weight: 700;
  color: var(--app-text-primary);
  letter-spacing: -0.02em;
}

.subtitle {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--app-text-secondary);
}

.remember-row {
  min-height: 36px;
  display: flex;
  align-items: center;
  margin-bottom: 12px;
}

.submit-btn {
  width: 100%;
  height: 44px;
  font-size: 15px;
  font-weight: 600 !important;
  box-shadow: 0 6px 16px rgba(0, 122, 255, 0.24);
}
.brand-icon--svg {
  width: 64px !important;
  height: 64px !important;
  background: transparent !important;
  box-shadow: none !important;
  filter: drop-shadow(0 8px 18px rgba(79, 70, 229, 0.28));
}
</style>
