<template>
  <div class="app-shell">
    <router-view />
    <van-tabbar route v-if="showTabbar" class="apple-tabbar" :border="false" safe-area-inset-bottom>
      <van-tabbar-item replace to="/" icon="wap-home-o">首页</van-tabbar-item>
      <van-tabbar-item replace to="/orders" icon="orders-o">订单</van-tabbar-item>
      <van-tabbar-item replace to="/chat" icon="chat-o">客服</van-tabbar-item>
      <van-tabbar-item replace to="/profile" icon="user-o">我的</van-tabbar-item>
    </van-tabbar>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';

const route = useRoute();
const showTabbar = computed(() => ['/', '/orders', '/chat', '/profile'].includes(route.path));
</script>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: var(--wm-bg-page);
}

.apple-tabbar {
  height: 54px;
  box-shadow: 0 -1px 0 var(--wm-hairline);
}

.apple-tabbar :deep(.van-tabbar-item__icon) {
  font-size: 21px;
  margin-bottom: 3px;
}

.apple-tabbar :deep(.van-tabbar-item--active) {
  font-weight: 600;
}
</style>
