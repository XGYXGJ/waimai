<template>
  <div class="hall">
    <van-nav-bar title="抢单大厅">
      <template #right>
        <van-icon name="service-o" size="18" @click="router.push('/me')" />
      </template>
    </van-nav-bar>

    <div class="status-banner-wrap">
      <div v-if="hasLoc" class="loc-pill">
        <span class="pulse-dot"></span>
        <span>已按实时距离排序，优先推荐附近订单</span>
      </div>
      <div v-else class="loc-pill loc-pill--warn">
        <van-icon name="info-o" size="14" />
        <span>未上报位置，当前按下单时间排序</span>
      </div>
    </div>

    <van-pull-refresh v-model="refreshing" @refresh="load">
      <div class="order-grid">
        <article class="order-card pressable" v-for="o in orders" :key="o.orderId">
          <div class="card-head">
            <div class="shop">
              <span class="shop-name">{{ o.merchantName || '未知商家' }}</span>
              <span v-if="o.pickupDistanceKm != null" class="dist-pill dist-pill--blue">
                取货 {{ formatDistance(o.pickupDistanceKm) }}
              </span>
              <span v-else class="dist-pill">距离未知</span>
            </div>
            <span class="order-no">#{{ String(o.orderNo || '').slice(-6) || o.orderId }}</span>
          </div>

          <div class="route-box">
            <div class="addr-line">
              <span class="route-dot route-dot--to"></span>
              <span class="addr-text">{{ o.addressText || '未填写收货地址' }}</span>
            </div>
            <div class="addr-line addr-sub" v-if="o.contact || o.phone">
              <van-icon name="phone-o" size="13" class="ico" />
              <span class="addr-text">{{ o.contact || '匿名' }} {{ o.phone }}</span>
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
            <van-button size="small" type="primary" color="var(--rider-primary)" round @click="grab(o.orderId)">
              立即抢单
            </van-button>
          </div>
        </article>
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
  background: var(--rider-bg-page);
  padding-bottom: calc(74px + env(safe-area-inset-bottom));
}

.status-banner-wrap {
  padding: 10px 12px 2px;
}

.loc-pill {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 13px;
  border-radius: 12px;
  background: var(--rider-primary-50);
  color: var(--rider-primary-dark);
  font-size: 12px;
  font-weight: 500;
}

.loc-pill--warn {
  background: var(--rider-amber-50);
  color: var(--rider-amber-text);
}

.pulse-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--rider-primary);
  box-shadow: 0 0 0 3px rgba(36, 180, 90, 0.22);
  flex-shrink: 0;
}

.order-grid {
  padding: 8px 12px 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.order-card {
  background: var(--rider-bg-card);
  padding: 15px 14px 14px;
  border-radius: var(--rider-radius-lg);
  border: 0.5px solid var(--rider-hairline);
  box-shadow: var(--rider-shadow-1);
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.shop {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
}

.shop-name {
  font-size: 16px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--rider-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dist-pill {
  flex-shrink: 0;
  padding: 2px 7px;
  border-radius: var(--rider-radius-full);
  background: var(--rider-bg-fill);
  color: var(--rider-text-3);
  font-size: 11px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.dist-pill--blue {
  background: var(--rider-blue-50);
  color: var(--rider-blue);
}

.order-no {
  font-size: 12px;
  color: var(--rider-text-4);
  font-variant-numeric: tabular-nums;
  flex-shrink: 0;
}

.route-box {
  padding: 10px 12px;
  border-radius: 12px;
  background: var(--rider-bg-page);
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.addr-line {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  color: var(--rider-text-1);
  font-size: 13px;
  font-weight: 500;
  line-height: 1.45;
}

.addr-sub {
  color: var(--rider-text-3);
  font-weight: 400;
  font-size: 12px;
}

.route-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  margin-top: 6px;
  flex-shrink: 0;
}

.route-dot--to {
  background: var(--rider-primary);
}

.ico {
  flex-shrink: 0;
  margin-top: 2px;
  color: var(--rider-text-3);
}

.addr-text {
  word-break: break-all;
}

.fee-row {
  display: flex;
  align-items: center;
  margin: 12px 0;
  padding: 10px 0;
  border-top: 0.5px solid var(--rider-hairline);
  border-bottom: 0.5px solid var(--rider-hairline);
}

.fee {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
}

.fee + .fee {
  border-left: 0.5px solid var(--rider-hairline);
}

.fee-label {
  font-size: 11px;
  color: var(--rider-text-3);
}

.fee-value {
  font-size: 14px;
  font-weight: 700;
  color: var(--rider-text-1);
  font-variant-numeric: tabular-nums;
}

.income .fee-value {
  color: var(--rider-primary);
  font-size: 17px;
}

.card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.time {
  font-size: 12px;
  color: var(--rider-text-4);
  font-variant-numeric: tabular-nums;
}

:deep(.card-foot .van-button--primary) {
  min-width: 88px;
  height: 36px;
  font-size: 13px;
  font-weight: 600;
  box-shadow: var(--rider-shadow-primary);
}

.load-failed {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 20px 0;
}

@media (min-width: 768px) {
  .order-grid {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 14px;
  }
}
</style>
