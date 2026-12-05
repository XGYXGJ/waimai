<template>
  <div>
    <!-- 对象存储（OSS 优先 + 本地双写兜底） -->
    <el-card style="margin-bottom: 16px">
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center; gap: 12px">
          <div style="display: flex; align-items: center; gap: 8px">
            <span>对象存储（线上 OSS 优先 · 本地兜底）</span>
            <el-tag :type="storage.onlineReady ? 'success' : 'warning'" size="small">
              {{ storage.onlineReady ? `在线：${storage.configuredProvider}` : '本地兜底中' }}
            </el-tag>
          </div>
          <div style="display: flex; gap: 8px">
            <el-button size="small" @click="loadStorage">刷新状态</el-button>
            <el-button size="small" type="primary" :loading="syncing" @click="syncLocalToOss">
              同步本地素材到 OSS
            </el-button>
          </div>
        </div>
      </template>
      <el-descriptions :column="3" border size="small">
        <el-descriptions-item label="当前提供方">{{ storage.configuredProvider || 'local' }}</el-descriptions-item>
        <el-descriptions-item label="已注册插件">{{ (storage.availableProviders || []).join(', ') || '—' }}</el-descriptions-item>
        <el-descriptions-item label="优先线上 OSS">{{ storage.preferOnline ? '是（失败自动回退本地）' : '否（仅本地）' }}</el-descriptions-item>
        <el-descriptions-item label="OSS 公网基址" :span="2">{{ storage.domain || '未配置' }}</el-descriptions-item>
        <el-descriptions-item label="对象前缀">{{ storage.prefix || '—' }}</el-descriptions-item>
        <el-descriptions-item label="本地兜底文件数">{{ storage.localFileCount ?? 0 }} 个</el-descriptions-item>
        <el-descriptions-item label="熔断冷却剩余">{{ storage.cooldownRemainSec ? `${storage.cooldownRemainSec}s` : '正常' }}</el-descriptions-item>
        <el-descriptions-item label="最近错误">{{ storage.lastError || '无' }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card>
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center">
          <span>系统参数配置</span>
          <el-tag type="info">修改后立即生效</el-tag>
        </div>
      </template>
      <el-alert type="info" :closable="false" style="margin-bottom: 16px"
        title="此处配置高德地图 Key、推荐算法权重等核心参数，保存后即时生效，无需重启。" />
      <el-alert type="warning" :closable="false" style="margin-bottom: 16px"
        title="AI 大模型相关配置（ai.llm.*）已迁移到「AI 模型」页面，支持多模型录入、启停与优先级降级；此处对它们已不再生效。" />
      <el-alert type="success" :closable="false" style="margin-bottom: 16px"
        title="配送计价（delivery.*）与平台抽成（commission.*）：起步费 + 超里程费用共同决定配送费；抽成比例用于结算平台/商家/骑手收入。改完即时生效，历史订单按当时快照结算不受影响。" />

      <el-table :data="configs">
        <el-table-column prop="configKey" label="配置项" width="220" />
        <el-table-column prop="description" label="说明" width="260" />
        <el-table-column label="值">
          <template #default="{ row }">
            <el-input v-model="row.configValue" :type="row.configKey.includes('api_key') ? 'password' : 'text'" placeholder="请输入值" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="save(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { apiConfigs, apiUpdateConfig, apiStorageStatus, apiStorageSyncLocal } from '@/api';

const configs = ref<any[]>([]);
const storage = ref<any>({});
const syncing = ref(false);

async function loadStorage() {
  try {
    storage.value = (await apiStorageStatus()) || {};
  } catch {}
}

async function syncLocalToOss() {
  syncing.value = true;
  try {
    const res: any = await apiStorageSyncLocal(false);
    ElMessage.success(
      `同步完成：共 ${res?.total ?? 0} 个，新上传 ${res?.uploaded ?? 0}，跳过 ${res?.skipped ?? 0}，失败 ${res?.failed ?? 0}`,
    );
    await loadStorage();
  } catch (e: any) {
    ElMessage.error(e?.message || '同步失败，请检查 .env 中的 OSS 配置');
  } finally {
    syncing.value = false;
  }
}

async function save(row: any) {
  try {
    await apiUpdateConfig(row.configKey, row.configValue || '');
    ElMessage.success('保存成功');
  } catch (e: any) {
    ElMessage.error(e.message);
  }
}

onMounted(async () => {
  loadStorage();
  try {
    configs.value = (await apiConfigs()) as any[];
  } catch {}
});
</script>
