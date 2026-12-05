<template>
  <div class="rider-shell">
    <router-view />
    <van-tabbar route v-if="showTabbar" class="apple-tabbar" :border="false" :style="{ zIndex: 100 }" safe-area-inset-bottom>
      <van-tabbar-item replace to="/" icon="orders-o">抢单大厅</van-tabbar-item>
      <van-tabbar-item replace to="/delivering" icon="logistics">进行中</van-tabbar-item>
      <van-tabbar-item replace to="/messages" icon="chat-o">消息</van-tabbar-item>
      <van-tabbar-item replace to="/history" icon="clock-o">历史</van-tabbar-item>
      <van-tabbar-item replace to="/me" icon="contact-o">我的</van-tabbar-item>
    </van-tabbar>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';

const route = useRoute();
/** 只有这几个是 tab 页；地图/沟通是二级页，隐藏 tabbar 由页面自己给出入口 */
const showTabbar = computed(() => ['/', '/delivering', '/messages', '/history', '/me'].includes(route.path));
</script>

<style scoped>
.rider-shell {
  min-height: 100vh;
  background: var(--rider-bg-page);
}

.apple-tabbar {
  height: 54px;
  box-shadow: 0 -1px 0 var(--rider-hairline);
}

.apple-tabbar :deep(.van-tabbar-item__icon) {
  font-size: 21px;
  margin-bottom: 3px;
}

.apple-tabbar :deep(.van-tabbar-item--active) {
  font-weight: 600;
}
</style>
