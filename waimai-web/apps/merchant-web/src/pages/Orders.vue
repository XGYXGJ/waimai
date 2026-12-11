<template>
  <div>
    <el-card>
      <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;">
        <el-tabs v-model="activeStatus" @tab-change="onTabChange" style="flex:1;">
          <el-tab-pane label="全部" name="" />
          <el-tab-pane label="待接单" name="PAID" />
          <el-tab-pane label="备餐中" name="ACCEPTED" />
          <el-tab-pane label="配送中" name="DELIVERING" />
          <el-tab-pane label="已完成" name="DELIVERED" />
        </el-tabs>
        <el-button size="small" type="success" plain :loading="exporting" @click="onExportCsv">导出订单 CSV</el-button>
      </div>
      <el-table :data="orders" v-loading="loading">
        <el-table-column prop="orderNo" label="订单号" width="165" />
        <el-table-column label="所点菜品与规格" min-width="220">
          <template #default="{ row }">
            <div v-if="(row.items || []).length" style="display:flex;flex-direction:column;gap:3px;">
              <div v-for="(it, idx) in row.items" :key="idx" style="font-size:12.5px;line-height:1.4;">
                <span>{{ it.dishName || it.name }}</span>
                <el-tag v-if="it.specText" size="small" type="warning" effect="plain" style="margin:0 4px;">{{ it.specText }}</el-tag>
                <span style="color:#888;">×{{ it.quantity }}</span>
              </div>
            </div>
            <span v-else style="color:#999;">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="顾客备注" width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.remark" style="color:#e67e22;">{{ row.remark }}</span>
            <span v-else style="color:#bbb;">无</span>
          </template>
        </el-table-column>
        <!-- 后端给的是 addressText；addressSnapshot 是原始 JSON，绑上去会显示一整段 JSON -->
        <el-table-column prop="addressText" label="地址" min-width="160" show-overflow-tooltip />
        <el-table-column label="金额" width="100">
          <template #default="{ row }">
            <span class="tabular-nums" style="font-weight: 600">¥{{ Number(row.payAmount || 0).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="95">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button v-if="row.status === 'PAID'" size="small" type="primary" @click="accept(row.id)">接单</el-button>
            <el-button v-if="row.status === 'PAID'" size="small" type="danger" @click="reject(row.id)">拒单</el-button>
            <el-button v-if="row.status === 'ACCEPTED'" size="small" type="success" @click="ready(row.id)">出餐</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        style="margin-top: 16px"
        layout="total, prev, pager, next"
        :total="total"
        :page-size="10"
        :current-page="page"
        @current-change="onPage"
      />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { exportCsv } from '@waimai/shared';
import { apiMerchantOrders, apiAcceptOrder, apiRejectOrder, apiReadyOrder } from '@/api';

const activeStatus = ref('');
const orders = ref<any[]>([]);
const loading = ref(false);
const exporting = ref(false);
const total = ref(0);
const page = ref(1);

/** 订单状态文案。必须是函数（el-table 插槽里按 statusText(row.status) 调用）。 */
function statusText(s?: string): string {
  return (
    {
      PENDING_PAYMENT: '待支付', PAID: '待接单', ACCEPTED: '备餐中', WAITING_PICKUP: '待取餐',
      DELIVERING: '配送中', DELIVERED: '已送达', CANCELLED: '已取消', REFUNDED: '已退款',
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

async function load() {
  loading.value = true;
  try {
    const data: any = await apiMerchantOrders(activeStatus.value, page.value);
    orders.value = data.records || [];
    total.value = data.total || 0;
  } catch (e: any) {
    // 原来只有 try/finally 没有 catch：请求失败会变成 unhandled rejection，
    // 表格继续显示上一批陈旧数据，且没有任何提示
    ElMessage.error(e?.message || '订单加载失败');
  } finally {
    loading.value = false;
  }
}

function onPage(p: number) {
  page.value = p;
  load();
}

/**
 * 切换状态筛选：必须回到第 1 页。
 * 原来直接 @tab-change="load"，page 沿用上一页 —— 在「已完成」翻到第 3 页再切到
 * 「待接单」，会请求 ?status=PAID&page=3，表格空白但总数和页码还停在原处。
 */
function onTabChange() {
  page.value = 1;
  load();
}

async function onExportCsv() {
  exporting.value = true;
  try {
    const data: any = await apiMerchantOrders(activeStatus.value, 1, 500);
    const list = data?.records || [];
    if (!list.length) {
      ElMessage.warning('暂无可导出的订单');
      return;
    }
    const headers = ['订单号', '状态', '收货地址', '商品额', '配送费', '用户实付', '商家预计实得', '备注', '下单时间'];
    const csvRows = list.map((o: any) => [
      o.orderNo || '',
      statusText(o.status),
      o.addressText || '',
      Number(o.dishAmount || 0).toFixed(2),
      Number(o.deliveryFee || 0).toFixed(2),
      Number(o.payAmount || 0).toFixed(2),
      Number(o.merchantIncome || 0).toFixed(2),
      o.remark || '',
      String(o.createdAt || '').replace('T', ' ').slice(0, 19),
    ]);
    exportCsv(`本店订单明细_${new Date().toISOString().slice(0, 10)}.csv`, headers, csvRows);
    ElMessage.success(`已导出 ${list.length} 笔订单`);
  } catch (e: any) {
    ElMessage.error(e?.message || '导出失败');
  } finally {
    exporting.value = false;
  }
}

// 接单/拒单/出餐都可能被服务端拒绝（例如单子已被骑手抢走），
// 不 catch 的话点击后毫无反应，用户会以为按钮坏了
async function accept(id: number) {
  try {
    await apiAcceptOrder(id);
    ElMessage.success('已接单');
  } catch (e: any) {
    ElMessage.error(e?.message || '接单失败');
  }
  load();
}
async function reject(id: number) {
  let reason = '商家拒单';
  try {
    const res: any = await ElMessageBox.prompt('请输入拒单原因（将自动全额退款给顾客）', '确认拒单', {
      confirmButtonText: '确认拒单',
      cancelButtonText: '取消',
      inputValue: '菜品售罄或暂无法出餐',
    });
    if (res?.value && String(res.value).trim()) reason = String(res.value).trim();
  } catch {
    return;
  }
  try {
    await apiRejectOrder(id, reason);
    ElMessage.success('已拒单并退款');
  } catch (e: any) {
    ElMessage.error(e?.message || '拒单失败');
  }
  load();
}
async function ready(id: number) {
  try {
    await apiReadyOrder(id);
    ElMessage.success('已出餐');
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败');
  }
  load();
}

onMounted(load);
</script>
