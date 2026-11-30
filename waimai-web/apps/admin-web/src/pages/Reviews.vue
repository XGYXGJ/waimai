<template>
  <el-card>
    <template #header>评价治理（负面评价待处理）</template>
    <el-table :data="records" @row-click="openDetail" row-class-name="clickable-row">
      <el-table-column prop="shopName" label="店铺" width="140" show-overflow-tooltip />
      <el-table-column prop="rating" label="评分" width="80">
        <template #default="{ row }">⭐ {{ row.rating }}</template>
      </el-table-column>
      <el-table-column prop="content" label="内容" show-overflow-tooltip />
      <el-table-column label="配图" width="140">
        <template #default="{ row }">
          <template v-if="row.images">
            <el-image
              v-for="url in parseImages(row.images)"
              :key="url"
              :src="url"
              style="width:40px;height:40px;margin-right:4px;border-radius:4px;cursor:pointer;"
              :preview-src-list="parseImages(row.images)"
              fit="cover"
              @click.stop
            />
          </template>
          <span v-else style="color:#ccc">无</span>
        </template>
      </el-table-column>
      <el-table-column label="情感" width="80">
        <template #default="{ row }">
          <el-tag :type="row.sentiment === 'NEG' ? 'danger' : row.sentiment === 'POS' ? 'success' : 'info'">
            {{ sentimentText(row.sentiment) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <el-button size="small" type="danger" @click.stop="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <!-- 详情抽屉 -->
  <el-drawer v-model="drawerVisible" title="评价详情" size="440px">
    <template v-if="current">
      <el-descriptions :column="1" border>
        <el-descriptions-item label="店铺">{{ current.shopName }}</el-descriptions-item>
        <el-descriptions-item label="评分">⭐ {{ current.rating }}</el-descriptions-item>
        <el-descriptions-item label="情感">
          <el-tag :type="current.sentiment === 'NEG' ? 'danger' : current.sentiment === 'POS' ? 'success' : 'info'">
            {{ sentimentText(current.sentiment) }}（{{ current.sentimentScore ?? '—' }}）
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="内容">{{ current.content }}</el-descriptions-item>
        <el-descriptions-item label="商家回复">{{ current.reply || '—' }}</el-descriptions-item>
        <el-descriptions-item label="时间">{{ current.createdAt }}</el-descriptions-item>
      </el-descriptions>
      <div v-if="current.images" style="margin-top:16px;">
        <div style="font-weight:600;margin-bottom:8px;">配图</div>
        <el-image
          v-for="url in parseImages(current.images)"
          :key="url"
          :src="url"
          style="width:80px;height:80px;margin:4px;border-radius:6px;"
          :preview-src-list="parseImages(current.images)"
          fit="cover"
        />
      </div>
      <div style="margin-top:20px;text-align:right;">
        <el-button type="danger" @click="remove(current)">删除此评价</el-button>
      </div>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { apiReviews, apiDeleteReview } from '@/api';

const records = ref<any[]>([]);
const drawerVisible = ref(false);
const current = ref<any>(null);

function sentimentText(s: string) {
  return { POS: '好评', NEU: '中性', NEG: '差评' }[s] || s || '—';
}

/** images 字段可能是逗号分隔字符串或 JSON 数组字符串，统一解析为 URL 数组 */
function parseImages(images: string): string[] {
  if (!images) return [];
  try {
    const parsed = JSON.parse(images);
    return Array.isArray(parsed) ? parsed.filter(Boolean) : [images];
  } catch {
    return images.split(',').map(s => s.trim()).filter(Boolean);
  }
}

function openDetail(row: any) {
  current.value = row;
  drawerVisible.value = true;
}

async function remove(row: any) {
  await ElMessageBox.confirm('确认删除该评价？', '提示', { type: 'warning' });
  await apiDeleteReview(row.id);
  ElMessage.success('已删除');
  drawerVisible.value = false;
  load();
}

async function load() {
  try {
    const data: any = await apiReviews();
    records.value = data.records || [];
  } catch {}
}

onMounted(load);
</script>

<style>
.clickable-row { cursor: pointer; }
.clickable-row:hover td { background: #f5f7fa !important; }
</style>
