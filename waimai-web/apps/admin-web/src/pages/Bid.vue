<template>
  <div>
    <el-card style="margin-bottom: 16px">
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center">
          <span>本周实时出价榜（{{ weekKey }}）</span>
          <span style="color: #909399; font-size: 13px; font-weight: normal">
            首页「本周星选」共 3 个展示位 · 价高者得 · 同价先到先得 · 每周一凌晨结算上一周存档
          </span>
        </div>
      </template>
      <el-table :data="board" empty-text="本周暂无商户出价">
        <el-table-column prop="rank" label="排名" width="80" />
        <el-table-column prop="shopName" label="商家" min-width="180" />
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
        <el-table-column label="营业状态" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.open" type="success">营业中</el-tag>
            <el-tag v-else type="danger">未营业</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card>
      <template #header>历史周中标存档</template>
      <el-table :data="history" empty-text="暂无结算存档，每周一凌晨自动结算上一周榜单">
        <el-table-column prop="weekKey" label="周" width="120" />
        <el-table-column prop="rankNo" label="名次" width="80" />
        <el-table-column prop="shopName" label="中标商家" min-width="180" />
        <el-table-column label="中标价（元）" width="140">
          <template #default="{ row }">¥{{ row.amount }}</template>
        </el-table-column>
        <el-table-column label="结算时间" width="170">
          <template #default="{ row }">{{ fmtTime(row.settledAt) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { apiBidHall, apiBidHallHistory } from '@/api';

const weekKey = ref('');
const board = ref<any[]>([]);
const history = ref<any[]>([]);

function fmtTime(v: string) {
  return (v || '').replace('T', ' ').slice(0, 16);
}

onMounted(async () => {
  try {
    const data: any = await apiBidHall();
    weekKey.value = data.weekKey || '';
    board.value = data.board || [];
  } catch {}
  try {
    history.value = (await apiBidHallHistory()) as any[];
  } catch {}
});
</script>
