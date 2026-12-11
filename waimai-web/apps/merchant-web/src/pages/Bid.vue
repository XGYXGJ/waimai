<template>
  <div>
    <el-card>
      <div style="display: flex; justify-content: space-between; margin-bottom: 16px">
        <span style="font-weight: 600">竞价投放</span>
        <el-button type="primary" @click="openCreate">新建投放</el-button>
      </div>
      <el-table :data="campaigns" v-loading="loading" empty-text="暂无搜索关键词竞价计划">
        <el-table-column prop="keyword" label="关键词" min-width="140" />
        <el-table-column label="出价（元/次点击）" width="150">
          <template #default="{ row }">¥{{ Number(row.bid || 0).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="日预算" width="110">
          <template #default="{ row }">¥{{ Number(row.dailyBudget || 0).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="今日花费" width="110">
          <template #default="{ row }">¥{{ Number(row.todaySpent || 0).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '投放中' : '已暂停' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button
              size="small"
              :type="row.status === 1 ? 'danger' : 'success'"
              :loading="togglingId === row.id"
              @click="toggle(row)"
            >
              {{ row.status === 1 ? '暂停' : '开启' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="showCreate" title="新建投放" width="500px">
      <el-form label-width="100px">
        <el-form-item label="关键词"><el-input v-model="form.keyword" placeholder="如：黄焖鸡、奶茶" /></el-form-item>
        <el-form-item label="出价"><el-input-number v-model="form.bid" :min="0.1" :precision="2" :step="0.5" /></el-form-item>
        <el-form-item label="日预算"><el-input-number v-model="form.dailyBudget" :min="1" :precision="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreate = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="create">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { apiCampaigns, apiCreateCampaign, apiCampaignStatus } from '@/api';

const campaigns = ref<any[]>([]);
const loading = ref(false);
const creating = ref(false);
const togglingId = ref<number | null>(null);
const showCreate = ref(false);
const form = ref<any>({ bid: 2, dailyBudget: 100 });

function openCreate() {
  form.value = { keyword: '', bid: 2, dailyBudget: 100 };
  showCreate.value = true;
}

async function create() {
  const kw = String(form.value.keyword || '').trim();
  if (!kw) {
    ElMessage.warning('请填写投放关键词');
    return;
  }
  if (!form.value.bid || Number(form.value.bid) <= 0) {
    ElMessage.warning('出价必须大于 0');
    return;
  }
  if (!form.value.dailyBudget || Number(form.value.dailyBudget) < Number(form.value.bid)) {
    ElMessage.warning('日预算不能低于单次出价');
    return;
  }
  creating.value = true;
  try {
    await apiCreateCampaign({ ...form.value, keyword: kw });
    ElMessage.success('投放计划创建成功');
    showCreate.value = false;
    await load();
  } catch (e: any) {
    ElMessage.error(e?.message || '创建失败');
  } finally {
    creating.value = false;
  }
}

async function toggle(row: any) {
  const nextStatus = row.status === 1 ? 0 : 1;
  try {
    await ElMessageBox.confirm(
      nextStatus === 0 ? `确定暂停关键词「${row.keyword}」的投放吗？` : `确定开启关键词「${row.keyword}」的投放吗？`,
      nextStatus === 0 ? '暂停投放' : '开启投放',
      { type: nextStatus === 0 ? 'warning' : 'info' },
    );
  } catch {
    return;
  }
  togglingId.value = row.id;
  try {
    await apiCampaignStatus(row.id, nextStatus);
    ElMessage.success(nextStatus === 1 ? '已开启投放' : '已暂停投放');
    await load();
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败');
  } finally {
    togglingId.value = null;
  }
}

async function load() {
  loading.value = true;
  try {
    campaigns.value = (await apiCampaigns()) as any[];
  } catch (e: any) {
    ElMessage.error(e?.message || '加载投放计划失败');
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>
