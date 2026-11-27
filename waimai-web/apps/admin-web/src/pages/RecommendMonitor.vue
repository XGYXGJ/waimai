<template>
  <div class="page">
    <h1 class="page-title">推荐系统监控</h1>

    <!-- 整体指标卡片 -->
    <div class="kpi-row">
      <div class="kpi-card" v-for="k in kpis" :key="k.label">
        <div class="kpi-label">{{ k.label }}</div>
        <div class="kpi-value" :style="k.color ? `color:${k.color}` : ''">{{ k.value }}</div>
        <div class="kpi-hint" v-if="k.hint">{{ k.hint }}</div>
      </div>
    </div>

    <!-- UserCF 状态 -->
    <div class="card">
      <h2 class="card-title">UserCF 批量计算状态</h2>
      <div class="cf-status">
        <div class="cf-row">
          <span class="cf-label">上次运行时间</span>
          <span class="cf-val">{{ lastRun }}</span>
        </div>
        <div class="cf-row">
          <span class="cf-label">覆盖菜品数（样本）</span>
          <span class="cf-val">{{ stats.sampled_dishes ?? '—' }}</span>
        </div>
        <div class="cf-row">
          <span class="cf-label">总曝光次数</span>
          <span class="cf-val">{{ fmtNum(stats.total_exposes) }}</span>
        </div>
        <div class="cf-row">
          <span class="cf-label">总点击次数</span>
          <span class="cf-val">{{ fmtNum(stats.total_clicks) }}</span>
        </div>
      </div>
    </div>

    <!-- 召回来源分布（饼图） -->
    <div class="card">
      <h2 class="card-title">近 7 天推荐曝光来源分布</h2>
      <div class="source-chart">
        <div
          v-for="s in sources"
          :key="s.label"
          class="source-bar-row"
        >
          <span class="source-label">{{ s.label }}</span>
          <div class="source-track">
            <div class="source-fill" :style="`width:${s.pct}%;background:${s.color}`"></div>
          </div>
          <span class="source-pct">{{ s.pct }}%</span>
        </div>
      </div>
    </div>

    <!-- 漏斗：曝光 → 点击 → 下单 -->
    <div class="card">
      <h2 class="card-title">推荐转化漏斗</h2>
      <div class="funnel">
        <div class="funnel-step" v-for="f in funnel" :key="f.label">
          <div class="funnel-bar-wrap">
            <div class="funnel-bar" :style="`width:${f.pct}%;background:${f.color}`"></div>
          </div>
          <div class="funnel-meta">
            <span class="funnel-label">{{ f.label }}</span>
            <span class="funnel-num">{{ fmtNum(f.value) }}</span>
            <span class="funnel-rate" v-if="f.rate != null">{{ f.rate }}%</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 刷新按钮 -->
    <div class="actions">
      <el-button type="primary" :loading="loading" @click="load">刷新指标</el-button>
      <span class="refresh-hint" v-if="refreshedAt">上次刷新：{{ refreshedAt }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { api } from '../api/index'

const loading = ref(false)
const stats = ref<any>({})
const sourceData = ref<{ source: string; count: number }[]>([])
const funnelData = ref({ expose: 0, click: 0, order: 0 })
const refreshedAt = ref('')

const SOURCE_COLOR: Record<string, string> = {
  USERCF: '#ff5a0066', ITEMCF: '#3c78ff66', TAG: '#8b5cf666',
  HOT: '#ef444466', GEO: '#10b98166',
}
const SOURCE_LABEL: Record<string, string> = {
  USERCF: '猜你喜欢(UserCF)', ITEMCF: '常一起点(ItemCF)',
  TAG: '口味匹配(Tag)', HOT: '近期热门(Hot)', GEO: '附近热销(Geo)',
}

const lastRun = computed(() => {
  const ts = stats.value.usercf_last_run
  if (!ts) return '—'
  const d = new Date(Number(ts) * 1000)
  return d.toLocaleString('zh-CN')
})

const overallCtr = computed(() => {
  const c = stats.value.overall_ctr
  return c != null ? (c * 100).toFixed(2) + '%' : '—'
})

const kpis = computed(() => [
  { label: '整体 CTR', value: overallCtr.value, color: '#ff5a00', hint: '点击/曝光' },
  { label: '总曝光', value: fmtNum(stats.value.total_exposes), hint: '近7天累计' },
  { label: '总点击', value: fmtNum(stats.value.total_clicks), hint: '近7天累计' },
  { label: '覆盖菜品', value: stats.value.sampled_dishes ?? '—', hint: 'CTR 有记录的菜品数' },
])

const sources = computed(() => {
  const total = sourceData.value.reduce((s, r) => s + r.count, 0) || 1
  return sourceData.value.map(r => ({
    label: SOURCE_LABEL[r.source] || r.source,
    pct:   Math.round(r.count / total * 100),
    color: SOURCE_COLOR[r.source] || '#94a3b8',
  })).sort((a, b) => b.pct - a.pct)
})

const funnel = computed(() => {
  const e = funnelData.value.expose || 0
  const c = funnelData.value.click  || 0
  const o = funnelData.value.order  || 0
  const max = Math.max(e, 1)
  return [
    { label: '曝光', value: e, pct: 100,                        color: '#94a3b8', rate: null },
    { label: '点击', value: c, pct: Math.round(c / max * 100),  color: '#ff5a00', rate: e ? (c / e * 100).toFixed(1) : '0.0' },
    { label: '下单', value: o, pct: Math.round(o / max * 100),  color: '#10b981', rate: c ? (o / c * 100).toFixed(1) : '0.0' },
  ]
})

function fmtNum(v: any) {
  const n = Number(v)
  if (!v && v !== 0) return '—'
  if (n >= 10000) return (n / 10000).toFixed(1) + 'w'
  return n.toLocaleString()
}

async function load() {
  loading.value = true
  try {
    // 推荐系统整体 CTR 统计
    const s: any = await api.get('/api/recommend/stats')
    stats.value = s.data || s

    // 推荐日志来源分布（近7天）
    const src: any = await api.get('/api/admin/recommend/source-stats')
    sourceData.value = src.data || src || []

    // 推荐漏斗数据（近7天）
    const fn: any = await api.get('/api/admin/recommend/funnel')
    funnelData.value = fn.data || fn || {}

    refreshedAt.value = new Date().toLocaleTimeString('zh-CN')
  } catch (e) {
    console.error('加载推荐监控数据失败', e)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.page { padding: 24px; }
.page-title { font-size: 20px; font-weight: 700; margin-bottom: 20px; color: #1a1a1a; }

/* KPI 卡片 */
.kpi-row { display: grid; grid-template-columns: repeat(auto-fill, minmax(160px, 1fr)); gap: 12px; margin-bottom: 20px; }
.kpi-card { background: #fff; border-radius: 12px; padding: 16px; box-shadow: 0 1px 4px rgba(0,0,0,.08); }
.kpi-label { font-size: 12px; color: #888; }
.kpi-value { font-size: 28px; font-weight: 700; margin: 6px 0 2px; color: #1a1a1a; }
.kpi-hint { font-size: 11px; color: #aaa; }

/* 通用卡片 */
.card { background: #fff; border-radius: 12px; padding: 20px; box-shadow: 0 1px 4px rgba(0,0,0,.08); margin-bottom: 16px; }
.card-title { font-size: 15px; font-weight: 600; color: #333; margin-bottom: 16px; }

/* CF 状态 */
.cf-status { display: flex; flex-direction: column; gap: 10px; }
.cf-row { display: flex; align-items: center; gap: 12px; font-size: 13px; }
.cf-label { color: #888; min-width: 140px; }
.cf-val { color: #333; font-weight: 500; }

/* 来源分布 */
.source-chart { display: flex; flex-direction: column; gap: 10px; }
.source-bar-row { display: flex; align-items: center; gap: 10px; }
.source-label { min-width: 160px; font-size: 12px; color: #555; }
.source-track { flex: 1; height: 10px; background: #f0f0f0; border-radius: 5px; overflow: hidden; }
.source-fill { height: 100%; border-radius: 5px; transition: width 0.6s ease; }
.source-pct { min-width: 36px; font-size: 12px; color: #888; text-align: right; }

/* 漏斗 */
.funnel { display: flex; flex-direction: column; gap: 10px; }
.funnel-step { display: flex; align-items: center; gap: 10px; }
.funnel-bar-wrap { flex: 1; height: 20px; background: #f0f0f0; border-radius: 4px; overflow: hidden; }
.funnel-bar { height: 100%; border-radius: 4px; transition: width 0.6s ease; }
.funnel-meta { display: flex; align-items: center; gap: 8px; min-width: 160px; }
.funnel-label { font-size: 13px; color: #555; min-width: 32px; }
.funnel-num { font-size: 13px; font-weight: 500; color: #333; }
.funnel-rate { font-size: 12px; color: #ff5a00; }

/* 刷新 */
.actions { display: flex; align-items: center; gap: 12px; margin-top: 8px; }
.refresh-hint { font-size: 12px; color: #aaa; }
</style>
