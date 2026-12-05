<template>
  <div class="delivering">
    <van-nav-bar title="进行中订单">
      <template #right>
        <van-icon name="service-o" size="18" @click="router.push('/me')" />
      </template>
    </van-nav-bar>
    <div class="order-grid">
      <article class="order-card" v-for="o in orders" :key="o.orderId">
        <div class="card-head">
          <span class="shop-name">{{ o.merchantName || '未知商家' }}</span>
          <span class="status-pill" :class="o.status === 'DELIVERING' ? 'status-pill--blue' : 'status-pill--amber'">
            {{ statusText(o.status) }}
          </span>
        </div>

        <div class="route-box">
          <div class="addr-line">
            <van-icon name="location" class="ico" />
            <span class="addr-text">{{ o.addressText || '未填写收货地址' }}</span>
          </div>
          <div class="addr-line addr-sub" v-if="o.contact || o.phone">
            <van-icon name="phone-o" class="ico-sub" />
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
            <span class="fee-value">{{ o.distanceKm == null ? '—' : formatDistance(o.distanceKm) }}</span>
          </div>
          <div class="fee income">
            <span class="fee-label">本单到手</span>
            <span class="fee-value">{{ formatMoney(o.riderIncome) }}</span>
          </div>
        </div>

        <div class="card-foot">
          <span class="order-no">#{{ String(o.orderNo || '').slice(-6) || o.orderId }}</span>
          <div class="ops">
            <van-button size="small" round plain icon="chat-o" @click="goChat(o.orderId)">沟通</van-button>
            <van-button size="small" round plain icon="location-o" @click="goMap(o.orderId)">地图</van-button>
            <van-button
              v-if="o.status === 'WAITING_PICKUP'"
              size="small"
              round
              type="primary"
              color="var(--rider-primary)"
              @click="pickup(o.orderId)"
            >
              确认取餐
            </van-button>
            <van-button
              v-if="o.status === 'DELIVERING'"
              size="small"
              round
              type="success"
              color="var(--rider-primary)"
              @click="deliver(o.orderId)"
            >
              确认送达
            </van-button>
          </div>
        </div>
      </article>
    </div>
    <van-empty v-if="!orders.length && !loadFailed" description="暂无进行中订单" />

    <!-- 加载失败与「没有订单」必须区分开：静默 catch 会让两者长得一模一样，
         排查时完全看不出是接口挂了还是本来就没单 -->
    <div v-if="loadFailed" class="load-failed">
      <van-empty :description="failMsg" />
      <van-button type="primary" round size="small" @click="load">重新加载</van-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { showToast } from 'vant';
import { apiDeliveries, apiPickup, apiDeliver } from '@/api';
import { formatDistance, formatMoney } from '@waimai/shared';

const router = useRouter();
const orders = ref<any[]>([]);
const loadFailed = ref(false);
const failMsg = ref('加载失败');

function goChat(orderId: number) {
  router.push(`/chat/${orderId}`);
}

/** 点整张卡片进地图：同时显示「我的位置」与「顾客位置」 */
function goMap(orderId: number) {
  router.push(`/map/${orderId}`);
}

/** 订单状态文案。必须是函数：模板里按 statusText(o.status) 调用，
 *  写成对象字面量的话 v-for 一渲染就会抛 "statusText is not a function"，
 *  连带把整个 vdom 搞坏（列表刷不出来、tabbar 也点不动）。 */
function statusText(s?: string): string {
  return (
    {
      WAITING_PICKUP: '待取餐',
      DELIVERING: '配送中',
      DELIVERED: '已送达',
    }[s || ''] || s || ''
  );
}

async function pickup(id: number) {
  try {
    await apiPickup(id);
    showToast('已取餐');
    load();
  } catch (e: any) {
    showToast(e.message);
  }
}

async function deliver(id: number) {
  try {
    await apiDeliver(id);
    showToast('已送达');
    load();
  } catch (e: any) {
    showToast(e.message);
  }
}

async function load() {
  loadFailed.value = false;
  try {
    orders.value = (await apiDeliveries()) as any[];
  } catch (e: any) {
    loadFailed.value = true;
    failMsg.value = e?.message || '加载失败，请确认后端已启动';
  }
}

onMounted(load);
</script>

<style scoped>
.delivering {
  min-height: 100vh;
  padding-bottom: calc(74px + env(safe-area-inset-bottom));
  background: var(--rider-bg-page);
}

.order-grid {
  padding: 12px 12px 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.order-card {
  background: var(--rider-bg-card);
  border-radius: var(--rider-radius-lg);
  padding: 15px 14px 14px;
  border: 0.5px solid var(--rider-hairline);
  box-shadow: var(--rider-shadow-1);
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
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

.status-pill {
  flex-shrink: 0;
  padding: 2px 9px;
  border-radius: var(--rider-radius-full);
  font-size: 11px;
  font-weight: 600;
}

.status-pill--amber {
  background: var(--rider-amber-50);
  color: var(--rider-amber-text);
}

.status-pill--blue {
  background: var(--rider-blue-50);
  color: var(--rider-blue);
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
  gap: 6px;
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

.ico {
  flex-shrink: 0;
  margin-top: 2px;
  color: var(--rider-primary);
  font-size: 14px;
}

.ico-sub {
  flex-shrink: 0;
  margin-top: 2px;
  color: var(--rider-text-3);
  font-size: 13px;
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

.fee.income .fee-value {
  color: var(--rider-primary);
  font-size: 17px;
}

.card-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.order-no {
  color: var(--rider-text-4);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.ops {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  justify-content: flex-end;
}

.ops :deep(.van-button) {
  min-height: 34px;
  font-size: 12px;
}

.ops :deep(.van-button--success),
.ops :deep(.van-button--primary) {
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
