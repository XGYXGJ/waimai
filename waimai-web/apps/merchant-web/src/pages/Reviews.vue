<template>
  <el-card>
    <template #header>
      <div class="rv-head">
        <div class="rv-head-left">
          <span class="rv-title">评价管理</span>
          <el-tag size="small" type="warning" effect="plain">均分 {{ avgRating }}</el-tag>
          <el-tag size="small" type="success" effect="plain">好评率 {{ goodRate }}%</el-tag>
          <el-tag size="small" type="info" effect="plain">共 {{ reviews.length }} 条</el-tag>
          <el-tag v-if="unrepliedCount > 0" size="small" type="danger" effect="plain">待回复 {{ unrepliedCount }} 条</el-tag>
        </div>
        <div class="rv-head-right">
          <el-radio-group v-model="filterMode" size="small">
            <el-radio-button value="all">全部</el-radio-button>
            <el-radio-button value="unreplied">待回复</el-radio-button>
            <el-radio-button value="neg">差评</el-radio-button>
          </el-radio-group>
          <el-button size="small" :loading="loading" @click="load">刷新</el-button>
        </div>
      </div>
    </template>
    <el-table :data="filteredReviews" v-loading="loading" empty-text="暂无符合条件的评价">
      <el-table-column prop="rating" label="评分" width="84">
        <template #default="{ row }">⭐ {{ row.rating }}</template>
      </el-table-column>
      <el-table-column prop="content" label="评价内容" min-width="200" show-overflow-tooltip />
      <el-table-column label="晒图" width="130">
        <template #default="{ row }">
          <div v-if="parseImages(row.images).length" class="rv-imgs">
            <el-image
              v-for="(img, idx) in parseImages(row.images).slice(0, 3)"
              :key="idx"
              :src="img"
              :preview-src-list="parseImages(row.images)"
              :initial-index="idx"
              preview-teleported
              class="rv-thumb"
              fit="cover"
            />
          </div>
          <span v-else style="color: #c0c4cc">—</span>
        </template>
      </el-table-column>
      <el-table-column label="情感" width="90">
        <template #default="{ row }">
          <el-tag v-if="row.sentiment" size="small" :type="row.sentiment === 'NEG' ? 'danger' : row.sentiment === 'POS' ? 'success' : 'info'">
            {{ sentimentText(row.sentiment) }}
          </el-tag>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column prop="reply" label="商家回复" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.reply || '—' }}</template>
      </el-table-column>
      <el-table-column label="评价时间" width="160">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="100" fixed="right">
        <template #default="{ row }">
          <el-button v-if="!row.reply" size="small" type="primary" plain :loading="replyingId === row.id" @click="reply(row)">回复</el-button>
          <el-tag v-else size="small" type="info" effect="plain">已回复</el-tag>
        </template>
      </el-table-column>
    </el-table>
  </el-card>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { formatDateTime } from '@waimai/shared';
import { apiShopInfo, apiMerchantReviews, apiReplyReview } from '@/api';

const reviews = ref<any[]>([]);
const loading = ref(false);
const filterMode = ref<'all' | 'unreplied' | 'neg'>('all');
const replyingId = ref<number | null>(null);

const avgRating = computed(() => {
  if (!reviews.value.length) return '5.0';
  const sum = reviews.value.reduce((s, r) => s + Number(r.rating || 0), 0);
  return (sum / reviews.value.length).toFixed(1);
});

const goodRate = computed(() => {
  if (!reviews.value.length) return 100;
  const good = reviews.value.filter((r) => Number(r.rating || 0) >= 4).length;
  return Math.round((good / reviews.value.length) * 100);
});

const unrepliedCount = computed(() => reviews.value.filter((r) => !r.reply).length);

const filteredReviews = computed(() => {
  if (filterMode.value === 'unreplied') return reviews.value.filter((r) => !r.reply);
  if (filterMode.value === 'neg') return reviews.value.filter((r) => r.sentiment === 'NEG' || Number(r.rating || 5) <= 2);
  return reviews.value;
});

function parseImages(raw: any): string[] {
  if (!raw) return [];
  if (Array.isArray(raw)) return raw.filter(Boolean);
  try {
    const arr = JSON.parse(String(raw));
    if (Array.isArray(arr)) return arr.filter(Boolean);
  } catch {}
  return String(raw).split(',').map((s) => s.trim()).filter(Boolean);
}

function sentimentText(s: string) {
  return { POS: '好评', NEU: '中性', NEG: '差评' }[s] || s;
}

async function reply(row: any) {
  let value = '';
  try {
    const res = await ElMessageBox.prompt('请输入回复内容，将展示在用户端商品评价区', '回复评价', {
      inputPlaceholder: '如：感谢您的好评与支持，欢迎下次光临！',
      inputValidator: (v) => (v && v.trim() ? true : '回复内容不能为空'),
    });
    value = (res.value || '').trim();
  } catch {
    return;
  }
  if (!value) return;
  replyingId.value = row.id;
  try {
    await apiReplyReview(row.id, value);
    ElMessage.success('回复成功');
    await load();
  } catch (e: any) {
    ElMessage.error(e?.message || '回复失败');
  } finally {
    replyingId.value = null;
  }
}

async function load() {
  loading.value = true;
  try {
    const shop: any = await apiShopInfo();
    const data: any = await apiMerchantReviews(shop.id);
    reviews.value = data.records || [];
  } catch (e: any) {
    ElMessage.error(e?.message || '加载评价失败');
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<style scoped>
.rv-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.rv-head-left,
.rv-head-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.rv-title {
  font-weight: 600;
  margin-right: 4px;
}
.rv-imgs {
  display: flex;
  gap: 4px;
}
.rv-thumb {
  width: 34px;
  height: 34px;
  border-radius: 6px;
}
</style>
