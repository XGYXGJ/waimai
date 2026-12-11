<template>
  <div class="cashier-page">
    <van-nav-bar title="模拟收银台" />

    <!-- 加载中 -->
    <div v-if="loading" class="state-box">
      <van-loading size="28" />
      <div class="state-text">正在获取支付信息…</div>
    </div>

    <!-- 待支付：展示金额，短暂确认后自动支付（访问即支付） -->
    <div v-else-if="phase === 'created'" class="state-box">
      <div class="brand-icon">
        <van-icon name="coupon-o" size="34" />
      </div>
      <van-tag plain type="warning" class="env-tag">模拟支付环境 · 不产生真实扣款</van-tag>
      <div class="amount price">{{ money(amount) }}</div>
      <div class="order-no">订单号 {{ orderNo }}</div>
      <van-button
        round block type="primary" color="var(--wm-primary)" class="pay-btn"
        :loading="paying" loading-text="支付处理中"
        @click="doPay"
      >确认支付（{{ countdown }}s）</van-button>
      <div class="tip">页面将于倒计时结束后自动确认支付</div>
    </div>

    <!-- 支付处理中 -->
    <div v-else-if="phase === 'paying'" class="state-box">
      <van-loading size="34" />
      <div class="state-text">支付处理中，请稍候…</div>
    </div>

    <!-- 成功（含「别人已代为支付」的场景） -->
    <div v-else-if="phase === 'success'" class="state-box">
      <div class="result-icon ok">
        <van-icon name="passed" size="44" />
      </div>
      <div class="result-text">支付成功</div>
      <div class="order-no">订单号 {{ orderNo }}</div>
      <div class="tip">本页面仅为模拟支付环境，可以直接关闭</div>
    </div>

    <!-- 已关闭（订单超时取消） -->
    <div v-else-if="phase === 'closed'" class="state-box">
      <div class="result-icon">
        <van-icon name="clock-o" size="44" />
      </div>
      <div class="result-text">支付单已关闭</div>
      <div class="order-no">{{ failReason || '订单已超时取消' }}</div>
    </div>

    <!-- 不存在 -->
    <div v-else class="state-box">
      <div class="result-icon">
        <van-icon name="info-o" size="44" />
      </div>
      <div class="result-text">支付单不存在</div>
      <div class="order-no">请核对二维码是否有效</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue';
import { useRoute } from 'vue-router';
import { showToast } from 'vant';
import { apiPayTrade, apiPayNotify } from '@/api';

const route = useRoute();
const tradeNo = String(route.params.tradeNo || '');

const loading = ref(true);
/** created(待支付) / paying(处理中) / success / closed / notfound */
const phase = ref<'created' | 'paying' | 'success' | 'closed' | 'notfound'>('created');
const amount = ref(0);
const orderNo = ref('');
const failReason = ref('');
const paying = ref(false);
const countdown = ref(3);

let autoTimer: number | null = null;
let cdTimer: number | null = null;

function money(v: any) {
  return Number(v || 0).toFixed(2);
}

function clearTimers() {
  if (autoTimer !== null) { clearTimeout(autoTimer); autoTimer = null; }
  if (cdTimer !== null) { clearInterval(cdTimer); cdTimer = null; }
}

/** 模拟网关回调：幂等，重复触发第二次直接返回成功 */
async function doPay() {
  if (paying.value) return;
  paying.value = true;
  phase.value = 'paying';
  try {
    await apiPayNotify(tradeNo);
    phase.value = 'success';
  } catch (e: any) {
    // 订单超时取消 / 支付单已关闭 / 模拟失败率触发
    if (e?.code === 40010) {
      await load(); // 重新拉状态，通常会落到 closed
    } else if (e?.code === 40017) {
      phase.value = 'closed';
      failReason.value = e?.message || '支付单已关闭';
    } else {
      // 模拟支付失败后停止自动倒计时，改为由用户手动点击重试，避免每 3 秒无限死循环扣款
      clearTimers();
      countdown.value = 0;
      phase.value = 'created';
      showToast(e?.message || '模拟支付失败，请手动点击重试');
    }
  } finally {
    paying.value = false;
  }
}

async function load() {
  loading.value = true;
  try {
    const t: any = await apiPayTrade(tradeNo);
    orderNo.value = t?.orderNo || '';
    amount.value = Number(t?.amount || 0);
    failReason.value = t?.failReason || '';
    const st = String(t?.status || '');
    if (st === 'CREATED') {
      phase.value = 'created';
      startCountdown();
    } else if (st === 'SUCCESS') {
      phase.value = 'success';
    } else if (st === 'CLOSED' || st === 'REFUNDED') {
      phase.value = 'closed';
    } else {
      phase.value = 'notfound';
    }
  } catch {
    phase.value = 'notfound';
  } finally {
    loading.value = false;
  }
}

/** 倒计时结束自动确认支付（「访问二维码即支付」的模拟语义） */
function startCountdown() {
  clearTimers();
  countdown.value = 3;
  cdTimer = window.setInterval(() => {
    countdown.value -= 1;
    if (countdown.value <= 0) clearTimers();
  }, 1000);
  autoTimer = window.setTimeout(() => {
    if (phase.value === 'created') doPay();
  }, 3200);
}

onMounted(load);
onUnmounted(clearTimers);
</script>

<style scoped>
.cashier-page {
  min-height: 100vh;
  background: var(--wm-bg-page);
}

.state-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  margin: var(--wm-space-3);
  padding: var(--wm-space-8) var(--wm-space-4);
  background: var(--wm-bg-card);
  border-radius: var(--wm-radius-lg);
  box-shadow: var(--wm-shadow-1);
  text-align: center;
}

.brand-icon {
  width: calc(var(--wm-tap-min) + var(--wm-space-5));
  height: calc(var(--wm-tap-min) + var(--wm-space-5));
  display: grid;
  place-items: center;
  border-radius: var(--wm-radius-full);
  background: var(--wm-primary-50);
  color: var(--wm-primary);
}

.env-tag {
  margin-top: var(--wm-space-3);
}

.amount {
  margin-top: var(--wm-space-4);
  font-size: var(--wm-font-2xl);
  font-weight: 700;
}

.order-no {
  margin-top: var(--wm-space-2);
  font-size: var(--wm-font-xs);
  word-break: break-all;
  color: var(--wm-text-4);
}

.result-icon {
  color: var(--wm-text-4);
}

.result-icon.ok {
  color: var(--wm-primary);
}

.result-text {
  margin-top: var(--wm-space-4);
  font-size: var(--wm-font-lg);
  font-weight: 600;
  color: var(--wm-text-1);
}

.state-text {
  margin-top: var(--wm-space-3);
  font-size: var(--wm-font-md);
  color: var(--wm-text-2);
}

.pay-btn {
  min-height: var(--wm-tap-min);
  margin-top: var(--wm-space-5);
  align-self: stretch;
  font-size: var(--wm-font-lg);
  font-weight: 600;
}

.tip {
  margin-top: var(--wm-space-3);
  font-size: var(--wm-font-xs);
  color: var(--wm-text-4);
}
</style>
