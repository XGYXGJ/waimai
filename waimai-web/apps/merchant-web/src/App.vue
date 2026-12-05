<template>
  <el-container v-if="showShell" class="apple-shell">
    <el-aside width="232px" class="apple-aside">
      <div class="brand">
        <div class="brand-badge">
          <el-icon :size="19"><Shop /></el-icon>
        </div>
        <div class="brand-text">
          <div class="brand-title">商户中心</div>
          <div class="brand-sub">Merchant Studio</div>
        </div>
      </div>

      <div class="nav-scroll">
        <div class="nav-group-label">日常经营</div>
        <el-menu :default-active="route.path" class="apple-menu" router>
          <el-menu-item index="/"><el-icon><HomeFilled /></el-icon><span>工作台</span></el-menu-item>
          <el-menu-item index="/orders"><el-icon><List /></el-icon><span>订单管理</span></el-menu-item>
          <el-menu-item index="/dishes"><el-icon><Food /></el-icon><span>菜品管理</span></el-menu-item>
          <el-menu-item index="/shop"><el-icon><Shop /></el-icon><span>店铺设置</span></el-menu-item>
        </el-menu>

        <div class="nav-group-label">营销与增长</div>
        <el-menu :default-active="route.path" class="apple-menu" router>
          <el-menu-item index="/traffic"><el-icon><PieChart /></el-icon><span>流量分析</span></el-menu-item>
          <el-menu-item index="/coupons"><el-icon><Ticket /></el-icon><span>优惠券</span></el-menu-item>
          <el-menu-item index="/bid"><el-icon><TrendCharts /></el-icon><span>竞价投放</span></el-menu-item>
          <el-menu-item index="/hall"><el-icon><Trophy /></el-icon><span>竞价大厅</span></el-menu-item>
          <el-menu-item index="/forecast"><el-icon><DataAnalysis /></el-icon><span>销量预测</span></el-menu-item>
        </el-menu>

        <div class="nav-group-label">顾客服务</div>
        <el-menu :default-active="route.path" class="apple-menu" router>
          <el-menu-item index="/reviews"><el-icon><ChatDotRound /></el-icon><span>评价管理</span></el-menu-item>
          <el-menu-item index="/im"><el-icon><ChatLineRound /></el-icon><span>顾客会话</span></el-menu-item>
        </el-menu>
      </div>
    </el-aside>

    <el-container class="apple-content-wrap">
      <el-header class="apple-header">
        <div class="header-left">
          <h1 class="page-heading">{{ currentTitle }}</h1>
        </div>
        <el-dropdown @command="handleCommand" trigger="click">
          <div class="account-pill">
            <span class="account-avatar">{{ avatarChar }}</span>
            <span class="account-name">{{ shopName || '商户' }}</span>
            <el-icon class="account-chevron"><ArrowDown /></el-icon>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="shop">店铺设置</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main class="apple-main">
        <div class="main-inner">
          <router-view />
        </div>
      </el-main>
    </el-container>
  </el-container>
  <router-view v-else />
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from 'vue';
import { useRouter, useRoute } from 'vue-router';
import { hasValidSession, clearAuth, get } from '@waimai/shared';

const router = useRouter();
const route = useRoute();

const TITLE_MAP: Record<string, string> = {
  '/': '经营工作台',
  '/orders': '订单管理',
  '/dishes': '菜品管理',
  '/shop': '店铺设置',
  '/coupons': '优惠券管理',
  '/bid': '竞价投放',
  '/hall': '竞价大厅',
  '/forecast': 'AI 销量预测',
  '/traffic': '店铺流量分析',
  '/reviews': '评价管理',
  '/im': '顾客会话与售后',
};

const currentTitle = computed(() => TITLE_MAP[route.path] || '商户中心');

const loggedIn = ref(hasValidSession());
const shopName = ref('');

function syncAuth() {
  loggedIn.value = hasValidSession();
}

watch(() => route.fullPath, syncAuth, { immediate: true });

const showShell = computed(() => route.path !== '/login' && loggedIn.value);
const avatarChar = computed(() => (shopName.value ? shopName.value.slice(0, 1) : '商'));

async function loadShopInfo() {
  if (!hasValidSession()) return;
  try {
    const data: any = await get('/merchant/shop/info');
    shopName.value = data?.shopName || '';
  } catch {
    /* 忽略店铺信息拉取失败 */
  }
}

watch(
  showShell,
  (visible) => {
    if (visible) {
      loadShopInfo();
    } else {
      shopName.value = '';
    }
  },
  { immediate: true }
);

function handleCommand(cmd: string) {
  if (cmd === 'shop') {
    router.push('/shop');
    return;
  }
  if (cmd === 'logout') {
    clearAuth();
    syncAuth();
    router.replace('/login');
  }
}

onMounted(() => {
  window.addEventListener('storage', syncAuth);
});

onUnmounted(() => {
  window.removeEventListener('storage', syncAuth);
});
</script>

<style scoped>
.apple-shell {
  height: 100vh;
  background: var(--app-bg-page);
  overflow: hidden;
}

.apple-aside {
  background: var(--app-material-bg);
  backdrop-filter: saturate(180%) blur(24px);
  -webkit-backdrop-filter: saturate(180%) blur(24px);
  border-right: 1px solid var(--app-separator);
  display: flex;
  flex-direction: column;
  user-select: none;
}

.brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 18px 18px 14px;
}

.brand-badge {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: linear-gradient(145deg, #ff8533, #ff6a00);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 12px rgba(255, 106, 0, 0.28);
  flex-shrink: 0;
}

.brand-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--app-text-primary);
  letter-spacing: -0.02em;
  line-height: 1.2;
}

.brand-sub {
  font-size: 11px;
  color: var(--app-text-tertiary);
  margin-top: 2px;
  letter-spacing: 0.01em;
}

.nav-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 4px 10px 18px;
}

.nav-group-label {
  font-size: 11px;
  font-weight: 600;
  color: var(--app-text-tertiary);
  padding: 12px 12px 5px;
  letter-spacing: 0.02em;
}

.apple-menu {
  border-right: none !important;
  background: transparent !important;
}

.apple-menu :deep(.el-menu-item) {
  height: 38px;
  line-height: 38px;
  border-radius: 10px;
  margin-bottom: 2px;
  padding: 0 12px !important;
  color: var(--app-text-secondary);
  font-size: 13.5px;
  font-weight: 500;
  transition: background-color 0.16s ease, color 0.16s ease;
}

.apple-menu :deep(.el-menu-item .el-icon) {
  font-size: 16px;
  margin-right: 10px;
  color: var(--app-text-tertiary);
  transition: color 0.16s ease;
}

.apple-menu :deep(.el-menu-item:hover) {
  background: rgba(60, 60, 67, 0.055) !important;
  color: var(--app-text-primary);
}

.apple-menu :deep(.el-menu-item:hover .el-icon) {
  color: var(--app-text-primary);
}

.apple-menu :deep(.el-menu-item.is-active) {
  background: var(--app-accent-soft) !important;
  color: var(--app-accent) !important;
  font-weight: 600;
}

.apple-menu :deep(.el-menu-item.is-active .el-icon) {
  color: var(--app-accent);
}

.apple-content-wrap {
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.apple-header {
  height: 58px !important;
  background: var(--app-material-bg);
  backdrop-filter: saturate(180%) blur(20px);
  -webkit-backdrop-filter: saturate(180%) blur(20px);
  border-bottom: 1px solid var(--app-separator);
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 24px !important;
  z-index: 10;
}

.page-heading {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: var(--app-text-primary);
  letter-spacing: -0.02em;
}

.account-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 4px 12px 4px 5px;
  border-radius: 999px;
  background: rgba(60, 60, 67, 0.05);
  border: 1px solid var(--app-separator);
  cursor: pointer;
  transition: background-color 0.16s ease;
}

.account-pill:hover {
  background: rgba(60, 60, 67, 0.09);
}

.account-avatar {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: linear-gradient(145deg, #ff8533, #ff6a00);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.account-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--app-text-primary);
}

.account-chevron {
  font-size: 12px;
  color: var(--app-text-tertiary);
}

.apple-main {
  flex: 1;
  overflow-y: auto;
  padding: 22px 24px 32px !important;
  background: var(--app-bg-page);
}

.main-inner {
  max-width: 1440px;
  margin: 0 auto;
}
</style>
