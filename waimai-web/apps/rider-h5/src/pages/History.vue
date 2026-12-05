<template>
  <div class="history">
    <van-nav-bar title="历史订单">
      <template #right>
        <van-icon name="service-o" size="18" @click="router.push('/me')" />
      </template>
    </van-nav-bar>
    <div class="order-grid">
      <article class="order-card" v-for="o in orders" :key="o.orderId">
        <div class="card-head">
          <span class="shop-name">{{ o.merchantName || '未知商家' }}</span>
          <span class="done-pill" :class="o.status === 'DELIVERED' ? 'done-pill--ok' : ''">
            {{ statusText(o.status) }}
          </span>
        </div>

        <div class="route-box">
          <div class="addr-line">
            <van-icon name="location-o" class="ico" />
            <span class="addr-text">{{ o.addressText || '未填写收货地址' }}</span>
          </div>
          <div class="addr-line addr-sub" v-if="o.contact || o.phone">
            <van-icon name="phone-o" class="ico" />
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
          <div class="foot-meta">
            <span class="order-no">{{ o.orderNo }}</span>
            <span class="time">{{ formatDateTime(o.deliveredTime || o.createdAt) }}</span>
          </div>
          <van-button
            size="mini"
            round
            plain
            type="primary"
            icon="chat-o"
            @click="router.push(`/chat/${o.orderId}`)"
          >
            联系顾客/商家
          </van-button>
        </div>
      </article>
    </div>
    <van-empty v-if="!orders.length && !loadFailed" description="暂无历史订单" />
    <div v-if="loadFailed" class="load-failed">
      <van-empty :description="failMsg" />
      <van-button type="primary" round size="small" @click="load">重新加载</van-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { apiHistory } from '@/api';
import { formatDistance, formatDateTime, formatMoney } from '@waimai/shared';

const router = useRouter();
const orders = ref<any[]>([]);
const loadFailed = ref(false);
const failMsg = ref('加载失败');

/** 订单状态文案。必须是函数（模板按 statusText(o.status) 调用）；
 *  写成对象字面量会在 v-for 渲染时抛 "statusText is not a function"。 */
function statusText(s?: string): string {
  return (
    {
      WAITING_PICKUP: '待取餐',
      DELIVERING: '配送中',
      DELIVERED: '已送达',
    }[s || ''] || s || ''
  );
}

async function load() {
  loadFailed.value = false;
  try {
    // 专用历史接口：原来这里调的是 /rider/deliveries，和「进行中」拿到的是同一份数据
    orders.value = (await apiHistory()) as any[];
  } catch (e: any) {
    loadFailed.value = true;
    failMsg.value = e?.message || '加载失败，请确认后端已启动';
  }
}

onMounted(load);
</script>

<style scoped>
.history {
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
  padding: 15px 14px 13px;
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
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.015em;
  color: var(--rider-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.done-pill {
  flex-shrink: 0;
  padding: 2px 9px;
  border-radius: var(--rider-radius-full);
  background: var(--rider-bg-fill);
  color: var(--rider-text-3);
  font-size: 11px;
  font-weight: 600;
}

.done-pill--ok {
  background: var(--rider-primary-50);
  color: var(--rider-primary-dark);
}

.route-box {
  padding: 9px 12px;
  border-radius: 12px;
  background: var(--rider-bg-page);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.addr-line {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  color: var(--rider-text-2);
  font-size: 13px;
  line-height: 1.45;
}

.addr-sub {
  font-size: 12px;
  color: var(--rider-text-3);
}

.ico {
  flex-shrink: 0;
  margin-top: 2px;
  color: var(--rider-text-4);
}

.addr-text {
  word-break: break-all;
}

.fee-row {
  display: flex;
  margin: 11px 0;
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
  font-size: 16px;
}

.card-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.foot-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.order-no,
.time {
  color: var(--rider-text-4);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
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
