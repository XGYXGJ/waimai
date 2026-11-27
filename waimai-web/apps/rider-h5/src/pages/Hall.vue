<template>
  <div class="hall">
    <van-nav-bar title="抢单大厅">
      <template #right>
        <van-icon name="service-o" size="18" @click="router.push('/me')" />
      </template>
    </van-nav-bar>

    <div v-if="hasLoc" class="loc-bar">
      <van-icon name="location-o" />
      <span>已按距离排序，优先派最近的单</span>
    </div>
    <div v-else class="loc-bar warn">
      <van-icon name="info-o" />
      <span>未上报位置，按下单时间排序</span>
    </div>

    <van-pull-refresh v-model="refreshing" @refresh="load">
      <div class="order-card" v-for="o in orders" :key="o.orderId">
        <div class="card-head">
          <div class="shop">
            <span class="shop-name">{{ o.merchantName || '未知商家' }}</span>
            <van-tag v-if="o.pickupDistanceKm != null" type="primary" plain round>
              取货 {{ formatDistance(o.pickupDistanceKm) }}
            </van-tag>
            <van-tag v-else type="default" plain round>距离未知</van-tag>
          </div>
          <span class="order-no">{{ o.orderNo }}</span>
        </div>

        <div class="card-addr">
          <div class="addr-line">
            <van-icon name="location-o" class="ico" />
            <span class="addr-text">{{ o.addressText || '未填写收货地址' }}</span>
          </div>
          <div class="addr-line" v-if="o.contact || o.phone">
            <van-icon name="phone-o" class="ico" />
            <span class="addr-text">
              {{ o.contact || '匿名' }} {{ o.phone }}
            </span>
          </div>
        </div>

        <div class="fee-row">
          <div class="fee">
            <span class="fee-label">配送费</span>
            <span class="fee-value">{{ formatMoney(o.deliveryFee) }}</span>
          </div>
          <div class="fee">
            <span class="fee-label">配送里程</span>
            <span class="fee-value">{{ distText(o.distanceKm) }}</span>
          </div>
          <div class="fee income">
            <span class="fee-label">预计到手</span>
            <span class="fee-value">{{ formatMoney(o.riderIncome) }}</span>
          </div>
        </div>

        <div class="card-foot">
          <span class="time">{{ formatDateTime(o.createdAt) }} 下单</span>
          <van-button size="small" type="primary" color="#07c160" round @click="grab(o.orderId)">
            抢单
          </van-button>
        </div>
      </div>
      <van-empty v-if="!orders.length && !loadFailed" description="暂无待接订单" />
      <!-- 区分「加载失败」与「暂无订单」：静默 catch 会让两者看起来一样 -->
      <div v-if="loadFailed" class="load-failed">
        <van-empty :description="failMsg" />
        <van-button type="primary" round size="small" @click="load">重新加载</van-button>
      </div>
    </van-pull-refresh>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { showToast } from 'vant';
import { apiHall, apiGrab, apiReportLocation } from '@/api';
import { formatDistance, formatDateTime, formatMoney } from '@waimai/shared';

const router = useRouter();
const orders = ref<any[]>([]);
const refreshing = ref(false);
const loadFailed = ref(false);
const failMsg = ref('加载失败');

/** 至少有一单算出了「骑手 → 商家」距离，说明位置已上报 */
const hasLoc = computed(() => orders.value.some((o) => o.pickupDistanceKm != null));

/** 商家 → 收货地址 的里程（商家可没配坐标，这时给个占位而不是空白） */
function distText(km?: number | null): string {
  return km == null ? '—' : formatDistance(km);
}

async function grab(id: number) {
  try {
    await apiGrab(id);
    showToast('抢单成功');
    router.push(`/map/${id}`);
  } catch (e: any) {
    showToast(e.message);
    load();
  }
}

/**
 * 进入大厅时自动请求地理位置并上报，从而触发服务端按距离排序。
 * 失败时静默降级（不阻断页面加载）。
 */
function requestAndReportLocation() {
  if (!navigator.geolocation) return;
  navigator.geolocation.getCurrentPosition(
    async (pos) => {
      try {
        await apiReportLocation(pos.coords.longitude, pos.coords.latitude);
        // 上报成功后重新拉取订单（此时服务端会按距离排序）
        await load();
      } catch {
        // 上报失败不影响使用
      }
    },
    () => {
      // 用户拒绝或定位失败，静默降级，提示保持"按下单时间排序"
    },
    { enableHighAccuracy: true, timeout: 8000, maximumAge: 30000 }
  );
}

async function load() {
  loadFailed.value = false;
  try {
    orders.value = (await apiHall()) as any[];
  } catch (e: any) {
    loadFailed.value = true;
    failMsg.value = e?.message || '加载失败，请确认后端已启动';
  }
  refreshing.value = false;
}

onMounted(async () => {
  await load();
  // 加载完后异步请求定位（不阻塞首屏）
  requestAndReportLocation();
});
</script>

<style scoped>
.hall {
  min-height: 100vh;
  background: #f0f4f0;
  padding-bottom: 80px;
  box-sizing: border-box;
}

:deep(.van-nav-bar) {
  background: #07c160;
}

:deep(.van-nav-bar .van-nav-bar__title) {
  color: #ffffff;
  font-weight: 600;
}

:deep(.van-nav-bar .van-icon) {
  color: #ffffff;
}

:deep(.van-nav-bar__text) {
  color: #ffffff;
}

.loc-bar {
  height: 6px;
  background: #07c160;
}

.loc-bar.warn {
  height: 36px;
  background: #fff7e6;
  color: #fa8c16;
  font-size: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 0 12px;
}

.order-card {
  background: #ffffff;
  margin: 10px 12px;
  padding: 16px;
  border-radius: 12px;
  box-shadow: 0 4px 16px rgba(7, 193, 96, 0.12), 0 2px 6px rgba(0, 0, 0, 0.06);
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.order-card:active {
  transform: scale(0.99);
  box-shadow: 0 8px 24px rgba(7, 193, 96, 0.22), 0 4px 10px rgba(0, 0, 0, 0.1);
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.shop {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
}

.shop-name {
  font-size: 15px;
  font-weight: bold;
  color: #1a1a1a;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.order-no {
  font-size: 12px;
  color: #999999;
  flex-shrink: 0;
  margin-left: 8px;
}

.card-addr {
  margin: 10px 0;
}

.addr-line {
  display: flex;
  gap: 4px;
  color: #333;
  font-size: 13px;
  line-height: 1.5;
}

.addr-line + .addr-line {
  margin-top: 2px;
}

.ico {
  flex-shrink: 0;
  margin-top: 2px;
  color: #07c160;
}

.addr-text {
  word-break: break-all;
}

.fee-row {
  display: flex;
  align-items: center;
  margin: 12px 0;
  padding: 10px 0;
  border-top: 1px solid #eef4ee;
  border-bottom: 1px solid #eef4ee;
}

.fee {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.fee + .fee {
  border-left: 1px solid #eef4ee;
}

.fee-label {
  font-size: 11px;
  color: #999999;
}

.fee-value {
  font-size: 14px;
  font-weight: bold;
  color: #333333;
}

.income .fee-value {
  color: #07c160;
  font-size: 16px;
}

.card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
}

.time {
  font-size: 12px;
  color: #999999;
}

:deep(.card-foot .van-button--primary) {
  min-width: 72px;
  height: 36px;
  font-size: 14px;
  font-weight: bold;
}

.load-failed {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 20px 0;
}
</style>
