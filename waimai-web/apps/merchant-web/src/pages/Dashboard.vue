<template>
  <div class="dashboard-page">
    <div class="kpi-grid">
      <div class="kpi-card" v-for="card in cards" :key="card.label">
        <div class="kpi-top">
          <span class="kpi-label">{{ card.label }}</span>
          <span class="kpi-icon" :style="{ background: card.bg, color: card.color }">
            <el-icon :size="16"><component :is="card.icon" /></el-icon>
          </span>
        </div>
        <div class="kpi-value tabular-nums" :style="{ color: card.highlight ? card.color : undefined }">
          {{ card.value }}
        </div>
      </div>
    </div>

    <el-card class="orders-card">
      <template #header>
        <div class="card-hd">
          <span>今日待处理订单</span>
          <el-tag v-if="pendingOrders.length" type="warning" size="small">
            {{ pendingOrders.length }} 笔待处理
          </el-tag>
          <el-tag v-else type="info" size="small">全部已处理</el-tag>
        </div>
      </template>
      <el-table :data="pendingOrders" empty-text="暂无待处理订单">
        <el-table-column prop="orderNo" label="订单号" min-width="170" />
        <!-- 后端给的是 addressText（拼好的可读文本）；addressSnapshot 是原始 JSON，
             直接绑到表格里会把整段 JSON 显示出来 -->
        <el-table-column prop="addressText" label="配送地址" min-width="200" show-overflow-tooltip />
        <el-table-column label="实付金额" width="110">
          <template #default="{ row }">
            <span class="amount-text tabular-nums">¥{{ Number(row.payAmount || 0).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190" align="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'PAID'" size="small" type="primary" @click="accept(row.id)">接单</el-button>
            <el-button v-if="row.status === 'PAID'" size="small" plain @click="reject(row.id)">拒单</el-button>
            <el-button v-if="row.status === 'ACCEPTED'" size="small" type="success" @click="ready(row.id)">出餐</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue';
import { ElMessage } from 'element-plus';
import { apiDashboard, apiMerchantOrders, apiAcceptOrder, apiRejectOrder, apiReadyOrder } from '@/api';
import { WsClient } from '@waimai/shared';

const cards = ref([
  { label: '今日营业额', value: '¥0.00', icon: 'Money', color: '#ff6a00', bg: 'rgba(255, 106, 0, 0.1)', highlight: true },
  { label: '今日订单量', value: '0', icon: 'List', color: '#007aff', bg: 'rgba(0, 122, 255, 0.1)', highlight: false },
  { label: '热销菜品', value: '-', icon: 'Food', color: '#24b45a', bg: 'rgba(36, 180, 90, 0.1)', highlight: false },
  { label: '店铺评分', value: '-', icon: 'Star', color: '#ff9500', bg: 'rgba(255, 149, 0, 0.12)', highlight: false },
]);
const pendingOrders = ref<any[]>([]);

/** 订单状态文案。必须是函数（模板插槽里按 statusText(row.status) 调用）。 */
function statusText(s?: string): string {
  return (
    {
      PENDING_PAYMENT: '待支付',
      PAID: '待接单',
      ACCEPTED: '备餐中',
      WAITING_PICKUP: '待取餐',
      DELIVERING: '配送中',
      DELIVERED: '已送达',
      CANCELLED: '已取消',
      REFUNDED: '已退款',
    }[s || ''] || s || ''
  );
}

function statusTagType(s?: string): any {
  return (
    {
      PAID: 'warning',
      ACCEPTED: 'primary',
      WAITING_PICKUP: 'primary',
      DELIVERING: 'primary',
      DELIVERED: 'success',
      CANCELLED: 'info',
      REFUNDED: 'info',
    }[s || ''] || 'info'
  );
}

async function loadDashboard() {
  try {
    const data: any = await apiDashboard();
    // 后端字段名是 todayGmv / todayOrders，原来这里读 todayAmount，条件永远不成立，
    // 「今日营业额」卡一直是 ¥0。
    if (data.todayGmv !== undefined) cards.value[0].value = `¥${Number(data.todayGmv).toFixed(2)}`;
    if (data.todayOrders !== undefined) cards.value[1].value = String(data.todayOrders);
    // 热销菜品：后端返回 [{dishName, count}]，取第一名；没有就保持 '-'
    const hot = Array.isArray(data.hotDishes) ? data.hotDishes[0] : null;
    cards.value[2].value = hot ? `${hot.dishName} (${hot.count})` : '-';
    if (data.rating !== undefined && data.rating !== null) {
      cards.value[3].value = Number(data.rating).toFixed(1);
    }
  } catch (e: any) {
    ElMessage.error(e?.message || '工作台数据加载失败');
  }
}

async function loadOrders() {
  try {
    const data: any = await apiMerchantOrders();
    pendingOrders.value = (data.records || []).filter((o: any) => ['PAID', 'ACCEPTED'].includes(o.status));
  } catch {
    // 拉不到就保持空态
  }
}

// 接单/拒单/出餐都可能被服务端拒绝（例如单子已被骑手抢走），
// 不 catch 的话点击后毫无反应，用户会以为按钮坏了。
async function accept(id: number) {
  try {
    await apiAcceptOrder(id);
    ElMessage.success('已接单');
  } catch (e: any) {
    ElMessage.error(e?.message || '接单失败');
  }
  loadOrders();
}
async function reject(id: number) {
  try {
    await apiRejectOrder(id, '商家拒单');
    ElMessage.success('已拒单');
  } catch (e: any) {
    ElMessage.error(e?.message || '拒单失败');
  }
  loadOrders();
}
async function ready(id: number) {
  try {
    await apiReadyOrder(id);
    ElMessage.success('已出餐');
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败');
  }
  loadOrders();
}

let ws: WsClient | null = null;
onMounted(() => {
  loadDashboard();
  loadOrders();
  // WebSocket 新订单提醒
  ws = new WsClient();
  ws.connect();
  ws.on('NEW_ORDER', () => {
    ElMessage.info('您有新的订单！');
    loadOrders();
    loadDashboard();
  });
});
// 不关的话每进一次工作台就多一条活连接 + 一个 30 秒心跳定时器
onUnmounted(() => ws?.close());
</script>

<style scoped>
.dashboard-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

@media (max-width: 1024px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.kpi-card {
  background: var(--app-bg-surface);
  border: 1px solid var(--app-separator);
  border-radius: var(--app-radius-lg);
  padding: 18px 20px;
  box-shadow: var(--app-shadow-card);
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.kpi-card:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.045);
}

.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.kpi-label {
  color: var(--app-text-secondary);
  font-size: 13px;
  font-weight: 500;
}

.kpi-icon {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.kpi-value {
  font-size: 26px;
  font-weight: 700;
  color: var(--app-text-primary);
  margin-top: 12px;
  letter-spacing: -0.02em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.card-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.amount-text {
  font-weight: 600;
  color: var(--app-text-primary);
}
</style>
