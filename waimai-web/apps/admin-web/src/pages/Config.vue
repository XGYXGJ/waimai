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

    <!-- 账号安全与登录图形验证码开关（参考 RuoYi-Vue 规范，实时控制四端登录页） -->
    <el-card style="margin-bottom: 16px">
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center; gap: 12px">
          <div style="display: flex; align-items: center; gap: 8px">
            <span>账号安全与登录验证码（四端实时联动）</span>
            <el-tag :type="captchaEnabled ? 'success' : 'info'" size="small">
              {{ captchaEnabled ? '已开启' : '已关闭' }}
            </el-tag>
          </div>
          <span style="font-size: 12px; color: #909399">
            对应 sys_config：sys.account.captchaEnabled / sys.account.captchaType
          </span>
        </div>
      </template>
      <div style="display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 20px">
        <div style="display: flex; flex-wrap: wrap; align-items: center; gap: 24px">
          <div style="display: flex; align-items: center; gap: 10px">
            <span style="font-size: 14px; font-weight: 500">登录图形验证码开关</span>
            <el-switch
              v-model="captchaEnabled"
              :loading="savingCaptcha"
              active-text="开启"
              inactive-text="关闭"
              @change="onToggleCaptcha"
            />
          </div>
          <div style="display: flex; align-items: center; gap: 10px">
            <span style="font-size: 14px; font-weight: 500">验证码模式</span>
            <el-radio-group v-model="captchaType" size="small" :disabled="savingCaptcha" @change="onChangeCaptchaType">
              <el-radio-button value="math">算术运算（如 7×3=?）</el-radio-button>
              <el-radio-button value="char">字符混合（4位防混淆）</el-radio-button>
            </el-radio-group>
          </div>
        </div>
        <div style="display: flex; align-items: center; gap: 10px">
          <span style="font-size: 12px; color: #909399">当前样式预览（点击刷新）：</span>
          <img
            v-if="captchaPreviewImg"
            :src="captchaPreviewImg"
            alt="验证码实时预览"
            title="点击刷新预览"
            style="height: 42px; border-radius: 6px; cursor: pointer; border: 1px solid #e4e7ed"
            @click="refreshCaptchaPreview"
          />
          <el-button v-else size="small" plain @click="refreshCaptchaPreview">加载预览</el-button>
        </div>
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center">
          <span>系统参数配置</span>
          <el-tag type="info">修改后立即生效</el-tag>
        </div>
      </template>
      <el-alert type="info" :closable="false" style="margin-bottom: 16px"
        title="此处配置高德地图 Key、推荐算法权重、配送计价（delivery.*）与平台抽成（commission.*），保存后即时生效。AI 大模型配置已迁至「AI 模型」页并已在此处自动隐藏。" />

      <el-table :data="visibleConfigs" v-loading="loadingConfigs">
        <el-table-column prop="configKey" label="配置项" width="220" />
        <el-table-column prop="description" label="说明" width="260" />
        <el-table-column label="值">
          <template #default="{ row }">
            <el-input
              v-model="row.configValue"
              :type="isSecretKey(row.configKey) ? 'password' : 'text'"
              :show-password="isSecretKey(row.configKey)"
              placeholder="请输入值"
            />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button size="small" type="primary" :loading="savingKey === row.configKey" @click="save(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { apiCaptcha } from '@waimai/shared';
import { apiConfigs, apiUpdateConfig, apiStorageStatus, apiStorageSyncLocal } from '@/api';

const configs = ref<any[]>([]);
const loadingConfigs = ref(false);
const savingKey = ref('');
const storage = ref<any>({});
const syncing = ref(false);
const captchaEnabled = ref(true);
const captchaType = ref<'math' | 'char'>('math');
const savingCaptcha = ref(false);
const captchaPreviewImg = ref('');

const visibleConfigs = computed(() =>
  configs.value.filter((c) => !/^(ai\.llm\.|llm\.)/i.test(String(c.configKey || ''))),
);

function isSecretKey(key?: string) {
  return /api_key|secret|security_code|password/i.test(String(key || ''));
}

async function refreshCaptchaPreview() {
  try {
    const res = await apiCaptcha(true);
    captchaPreviewImg.value = res?.image || '';
  } catch {}
}

function syncCaptchaStateFromConfigs() {
  const enRow = configs.value.find((c) => c.configKey === 'sys.account.captchaEnabled');
  if (enRow) {
    const v = String(enRow.configValue || '').trim().toLowerCase();
    captchaEnabled.value = v === 'true' || v === '1';
  }
  const tpRow = configs.value.find((c) => c.configKey === 'sys.account.captchaType');
  if (tpRow) {
    captchaType.value = String(tpRow.configValue || '').trim().toLowerCase() === 'char' ? 'char' : 'math';
  }
}

async function onToggleCaptcha(val: string | number | boolean) {
  const enabled = Boolean(val);
  savingCaptcha.value = true;
  try {
    const strVal = enabled ? 'true' : 'false';
    await apiUpdateConfig('sys.account.captchaEnabled', strVal);
    const row = configs.value.find((c) => c.configKey === 'sys.account.captchaEnabled');
    if (row) row.configValue = strVal;
    ElMessage.success(enabled ? '已开启四端登录图形验证码' : '已关闭四端登录图形验证码');
    await refreshCaptchaPreview();
  } catch (e: any) {
    captchaEnabled.value = !enabled;
    ElMessage.error(e?.message || '切换失败');
  } finally {
    savingCaptcha.value = false;
  }
}

async function onChangeCaptchaType(val: string | number | boolean | undefined) {
  const nextType = val === 'char' ? 'char' : 'math';
  savingCaptcha.value = true;
  try {
    await apiUpdateConfig('sys.account.captchaType', nextType);
    const row = configs.value.find((c) => c.configKey === 'sys.account.captchaType');
    if (row) row.configValue = nextType;
    ElMessage.success(nextType === 'char' ? '已切换为 4 位字符验证码' : '已切换为算术运算验证码');
    await refreshCaptchaPreview();
  } catch (e: any) {
    ElMessage.error(e?.message || '切换失败');
  } finally {
    savingCaptcha.value = false;
  }
}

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
  savingKey.value = row.configKey;
  try {
    await apiUpdateConfig(row.configKey, row.configValue || '');
    syncCaptchaStateFromConfigs();
    if (row.configKey === 'sys.account.captchaEnabled' || row.configKey === 'sys.account.captchaType') {
      refreshCaptchaPreview();
    }
    ElMessage.success('保存成功');
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败');
  } finally {
    savingKey.value = '';
  }
}

onMounted(async () => {
  loadStorage();
  loadingConfigs.value = true;
  try {
    configs.value = (await apiConfigs()) as any[];
    syncCaptchaStateFromConfigs();
  } catch (e: any) {
    ElMessage.error(e?.message || '加载系统参数失败');
  } finally {
    loadingConfigs.value = false;
  }
  refreshCaptchaPreview();
});
</script>
