<template>
  <div>
    <el-card>
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; flex-wrap: wrap; gap: 8px">
        <span style="font-weight: 600; font-size: 16px">
          竞价大厅
          <el-tag size="small" style="margin-left: 8px">{{ weekKey }}</el-tag>
        </span>
        <span style="color: #909399; font-size: 13px">
          每周 3 个首页「本周星选」展示位 · 价高者得 · 同价先到先得 · 出价即时生效
        </span>
      </div>

      <!-- 我的出价 -->
      <el-card shadow="never" style="margin-bottom: 16px">
        <el-row :gutter="16" align="middle">
          <el-col :span="8">
            <div style="color: #909399; font-size: 13px">我的本周出价</div>
            <div style="font-size: 28px; font-weight: 700; color: #409eff; margin-top: 4px">
              {{ myAmount != null ? '¥' + myAmount : '未出价' }}
            </div>
          </el-col>
          <el-col :span="6">
            <div style="color: #909399; font-size: 13px">当前排名</div>
            <div style="margin-top: 6px">
              <el-tag v-if="myRank" :type="myRank <= 3 ? 'success' : 'info'" size="large">
                第 {{ myRank }} 名 {{ myRank <= 3 ? '· 已上榜' : '· 未上榜' }}
              </el-tag>
              <el-tag v-else type="info" size="large">尚未参与</el-tag>
            </div>
          </el-col>
          <el-col :span="10">
            <div style="display: flex; gap: 8px; align-items: center">
              <el-input-number v-model="offerAmount" :min="0.1" :max="99999" :precision="2" :step="10" style="flex: 1" />
              <el-button type="primary" :loading="submitting" @click="submitOffer">
                {{ myAmount != null ? '改价' : '出价' }}
              </el-button>
            </div>
            <div style="color: #c0c4cc; font-size: 12px; margin-top: 6px">
              出价（元/周），按自然周结算；改价不改变「先到先得」的时间顺序
            </div>
          </el-col>
        </el-row>
      </el-card>

      <!-- 实时榜单 -->
      <el-table :data="board" :row-class-name="rowClass" empty-text="本周暂无商户出价，抢占展示位正当时">
        <el-table-column prop="rank" label="排名" width="80" />
        <el-table-column label="商家" min-width="180">
          <template #default="{ row }">
            {{ row.shopName }}
            <el-tag v-if="row.isSelf" size="small" type="warning" style="margin-left: 6px">我的</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="周出价（元）" width="140">
          <template #default="{ row }">¥{{ row.amount }}</template>
        </el-table-column>
        <el-table-column label="首次出价时间" width="170">
          <template #default="{ row }">{{ fmtTime(row.offerTime) }}</template>
        </el-table-column>
        <el-table-column label="展示位" width="110">
          <template #default="{ row }">
            <el-tag v-if="row.onSlot" type="success">本周星选</el-tag>
            <el-tag v-else type="info">未上榜</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { apiBidHall, apiBidHallOffer } from '@/api';

const weekKey = ref('');
const board = ref<any[]>([]);
const myAmount = ref<number | null>(null);
const myRank = ref<number | null>(null);
const offerAmount = ref<number | null>(null);
const submitting = ref(false);

function fmtTime(v: string) {
  return (v || '').replace('T', ' ').slice(0, 16);
}

function rowClass({ row }: { row: any }) {
  return row.isSelf ? 'hall-row-self' : '';
}

async function load() {
  try {
    const data: any = await apiBidHall();
    weekKey.value = data.weekKey || '';
    board.value = data.board || [];
    myAmount.value = data.myAmount != null ? Number(data.myAmount) : null;
    myRank.value = data.myRank ?? null;
    if (offerAmount.value == null && myAmount.value != null) {
      offerAmount.value = myAmount.value;
    }
  } catch (e: any) {
    ElMessage.error(e.message);
  }
}

async function submitOffer() {
  if (offerAmount.value == null || offerAmount.value <= 0) {
    ElMessage.warning('请输入大于 0 的出价金额');
    return;
  }
  submitting.value = true;
  try {
    await apiBidHallOffer(offerAmount.value);
    ElMessage.success(myAmount.value != null ? '改价成功' : '出价成功');
    await load();
  } catch (e: any) {
    ElMessage.error(e.message);
  } finally {
    submitting.value = false;
  }
}

onMounted(load);
</script>

<style>
.el-table .hall-row-self {
  --el-table-tr-bg-color: var(--el-color-warning-light-9);
}
</style>
