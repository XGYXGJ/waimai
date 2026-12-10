<template>
  <div class="oplogs-page">
    <el-card>
      <template #header>
        <div class="hd">
          <span>审计操作日志</span>
          <div class="ops">
            <el-select
              v-model="action"
              placeholder="全部动作类型"
              clearable
              style="width: 190px"
              @change="onFilter"
            >
              <el-option v-for="(label, code) in ACTION_LABELS" :key="code" :label="label" :value="code" />
            </el-select>
            <el-button type="primary" plain @click="load">刷新</el-button>
            <el-button @click="onExport" :loading="exporting">导出 CSV</el-button>
          </div>
        </div>
      </template>

      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="76" />
        <el-table-column label="操作类型" width="150">
          <template #default="{ row }">
            <el-tag size="small" :type="actionTagType(row.action)">
              {{ ACTION_LABELS[row.action] || row.action }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="目标对象" width="170">
          <template #default="{ row }">
            <span>{{ TARGET_LABELS[row.targetType] || row.targetType }} #{{ row.targetId }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="detail" label="操作详情" min-width="260" show-overflow-tooltip />
        <el-table-column prop="adminId" label="操作人ID" width="96" />
        <el-table-column prop="ip" label="来源 IP" width="136" />
        <el-table-column label="操作时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          :page-size="size"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="load"
        />
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { formatDateTime, exportCsv } from '@waimai/shared';
import { apiOperationLogs } from '@/api';

const ACTION_LABELS: Record<string, string> = {
  AUDIT_MERCHANT: '审核商户',
  AUDIT_RIDER: '审核骑手',
  CHANGE_USER_STATUS: '用户启停/封禁',
  REFUND_ORDER: '人工退款',
  DELETE_REVIEW: '删除违规评价',
  AUDIT_CAMPAIGN: '审核竞价计划',
};

const TARGET_LABELS: Record<string, string> = {
  MERCHANT: '商户',
  RIDER: '骑手',
  USER: '用户',
  ORDER: '订单',
  REVIEW: '评价',
  BID_CAMPAIGN: '竞价计划',
};

function actionTagType(code?: string): 'success' | 'warning' | 'danger' | 'info' | 'primary' {
  if (code === 'REFUND_ORDER' || code === 'DELETE_REVIEW') return 'danger';
  if (code === 'CHANGE_USER_STATUS') return 'warning';
  if (code === 'AUDIT_MERCHANT' || code === 'AUDIT_RIDER') return 'success';
  return 'primary';
}

const action = ref('');
const rows = ref<any[]>([]);
const total = ref(0);
const page = ref(1);
const size = 20;
const loading = ref(false);
const exporting = ref(false);

async function load() {
  loading.value = true;
  try {
    const res: any = await apiOperationLogs({
      action: action.value || undefined,
      page: page.value,
      size,
    });
    rows.value = res?.records || [];
    total.value = Number(res?.total || 0);
  } catch (e: any) {
    ElMessage.error(e?.message || '加载操作日志失败');
  } finally {
    loading.value = false;
  }
}

function onFilter() {
  page.value = 1;
  load();
}

async function onExport() {
  exporting.value = true;
  try {
    const res: any = await apiOperationLogs({
      action: action.value || undefined,
      page: 1,
      size: 500,
    });
    const list = res?.records || [];
    if (!list.length) {
      ElMessage.warning('暂无可导出的日志');
      return;
    }
    const headers = ['ID', '操作类型', '目标类型', '目标ID', '详情', '管理员ID', '来源IP', '时间'];
    const data = list.map((r: any) => [
      r.id,
      ACTION_LABELS[r.action] || r.action,
      TARGET_LABELS[r.targetType] || r.targetType,
      r.targetId,
      r.detail || '',
      r.adminId,
      r.ip || '',
      r.createdAt || '',
    ]);
    exportCsv(`操作审计日志_${new Date().toISOString().slice(0, 10)}.csv`, headers, data);
    ElMessage.success(`已导出 ${list.length} 条操作日志`);
  } catch (e: any) {
    ElMessage.error(e?.message || '导出失败');
  } finally {
    exporting.value = false;
  }
}

onMounted(load);
</script>

<style scoped>
.hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.ops {
  display: flex;
  align-items: center;
  gap: 10px;
}
.pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>
