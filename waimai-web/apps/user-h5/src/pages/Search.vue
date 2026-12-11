<template>
  <div class="search-page">
    <van-nav-bar left-arrow @click-left="$router.back()">
      <template #title>
        <van-search v-model="keyword" placeholder="搜索商家、菜品" @search="search" @clear="onClear" autofocus />
      </template>
    </van-nav-bar>

    <!-- 搜索历史 -->
    <section class="card" v-if="!searched && history.length">
      <h2 class="block-title">
        <van-icon name="clock-o" size="14" />
        <span>搜索历史</span>
      </h2>
      <div class="tags">
        <van-tag v-for="(h, i) in history" :key="i" plain class="h-tag" @click="keyword = h; search()">{{ h }}</van-tag>
      </div>
    </section>

    <!-- 搜索结果 -->
    <section class="card" v-if="searched">
      <h2 class="block-title">
        <van-icon name="shop-o" size="14" />
        <span>搜索结果</span>
      </h2>

      <div v-if="searching" class="search-loading">
        <van-loading size="22">搜索中…</van-loading>
      </div>

      <template v-else>
        <div class="list">
          <div
            class="merchant-item"
            v-for="(m, idx) in merchants"
            :key="m.id"
            @click="openMerchant(m, idx)"
          >
            <div class="merchant-body">
              <div class="merchant-name">
                <span class="merchant-title">{{ m.shopName }}</span>
                <van-tag v-if="m.isAd" type="warning" plain size="mini">广告</van-tag>
              </div>
              <div class="merchant-meta">
                <van-icon name="star" size="11" class="meta-icon" />
                <span>{{ m.rating || 4.5 }}</span>
                <span class="meta-dot">·</span>
                <span>月售{{ m.monthlySales || 0 }}</span>
                <template v-if="m.minOrderAmount != null">
                  <span class="meta-dot">·</span>
                  <span>起送¥{{ m.minOrderAmount }}</span>
                </template>
                <template v-if="m.deliveryFee != null">
                  <span class="meta-dot">·</span>
                  <span>配送¥{{ m.deliveryFee }}</span>
                </template>
                <template v-if="m.distanceKm != null">
                  <span class="meta-dot">·</span>
                  <span>{{ Number(m.distanceKm).toFixed(1) }}km</span>
                </template>
              </div>
            </div>
            <van-icon name="arrow" size="12" class="item-arrow" />
          </div>
        </div>

        <template v-if="dishes.length">
          <h2 class="block-title dish-title">相关菜品</h2>
          <div
            class="dish-item"
            v-for="d in dishes"
            :key="d.dishId"
            @click="$router.push({ path: `/merchant/${d.merchantId}`, query: { source: 'SEARCH' } })"
          >
            <span class="dish-name">{{ d.dishName }}</span>
            <span class="price">{{ d.price }}</span>
          </div>
        </template>

        <van-empty v-if="!merchants.length && !dishes.length" description="未找到相关内容" />
      </template>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref, watch, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { getSavedLocation } from '@waimai/shared';
import { apiMerchantList, apiSearchDishes, apiSearchHistory, apiSaveSearch, apiAdClick } from '@/api';
import { trackImpressions, type TrafficSource } from '@/utils/traffic';

const route = useRoute();
const router = useRouter();
const keyword = ref((route.query.keyword as string) || '');
const history = ref<string[]>([]);
const merchants = ref<any[]>([]);
const dishes = ref<any[]>([]);
const searched = ref(false);
const searching = ref(false);

function onClear() {
  searched.value = false;
  merchants.value = [];
  dishes.value = [];
}

watch(keyword, (val) => {
  if (!val.trim() && searched.value) {
    onClear();
  }
});

function openMerchant(m: any, idx: number) {
  if (m?.isAd && m?.adCampaignId) {
    apiAdClick(Number(m.adCampaignId), idx + 1).catch(() => {});
  }
  router.push({ path: `/merchant/${m.id}`, query: { source: m?.isAd ? 'SEARCH_AD' : 'SEARCH' } });
}

async function search() {
  const k = keyword.value.trim();
  if (!k) return;
  searched.value = true;
  searching.value = true;
  apiSaveSearch(k);
  const loc = getSavedLocation();
  try {
    const [mRes, dRes] = await Promise.allSettled([
      apiMerchantList({ keyword: k, lng: loc?.lng, lat: loc?.lat }),
      apiSearchDishes(k),
    ]);
    if (mRes.status === 'fulfilled') {
      const m: any = mRes.value;
      merchants.value = m.records || [];
      trackImpressions(
        merchants.value.map((x: any) => ({
          merchantId: x.id,
          source: (x.isAd ? 'SEARCH_AD' : 'SEARCH') as TrafficSource,
        }))
      );
    } else {
      merchants.value = [];
    }
    if (dRes.status === 'fulfilled') {
      const d: any = dRes.value;
      dishes.value = d.records || [];
      trackImpressions(
        dishes.value
          .filter((x: any) => x.merchantId)
          .map((x: any) => ({ merchantId: x.merchantId, source: 'SEARCH' as TrafficSource }))
      );
    } else {
      dishes.value = [];
    }
  } finally {
    searching.value = false;
  }
}

onMounted(async () => {
  try {
    const data: any = await apiSearchHistory();
    history.value = (data.records || []).map((h: any) => h.keyword);
  } catch {}
  if (keyword.value) search();
});
</script>

<style scoped>
.search-page {
  min-height: 100vh;
  background: var(--wm-bg-page);
  padding-bottom: calc(var(--wm-space-6) + env(safe-area-inset-bottom));
}

/* 导航栏里的搜索框：撑到 44px 的可点高度 */
.search-page :deep(.van-nav-bar) {
  background: var(--wm-bg-card);
}

.search-page :deep(.van-search) {
  padding: 0;
}

.search-page :deep(.van-search__content) {
  display: flex;
  align-items: center;
  min-height: var(--wm-tap-min);
  background: var(--wm-bg-page);
}

.search-page :deep(.van-field__control) {
  color: var(--wm-text-1);
  font-size: var(--wm-font-md);
}

.search-page :deep(.van-field__control)::placeholder {
  color: var(--wm-text-4);
}

/* ---------------- 通用卡片 ---------------- */
.card {
  margin: var(--wm-space-3);
  padding: var(--wm-space-4);
  background: var(--wm-bg-card);
  border-radius: var(--wm-radius-lg);
  box-shadow: var(--wm-shadow-1);
}

.block-title {
  display: inline-flex;
  align-items: center;
  gap: var(--wm-space-1);
  margin-bottom: var(--wm-space-3);
  font-size: var(--wm-font-lg);
  font-weight: 600;
  line-height: var(--wm-leading-tight);
  color: var(--wm-text-1);
}

.dish-title {
  margin-top: var(--wm-space-5);
}

/* ---------------- 搜索历史 ---------------- */
.tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--wm-space-2);
}

.h-tag {
  display: inline-flex;
  align-items: center;
  min-height: var(--wm-tap-min);
  padding: 0 var(--wm-space-4);
  border: 1px solid var(--wm-primary-100);
  border-radius: var(--wm-radius-full);
  background: var(--wm-primary-50);
  color: var(--wm-primary-dark);
  font-size: var(--wm-font-sm);
  cursor: pointer;
}

.h-tag:active {
  border-color: var(--wm-primary-200);
}

/* ---------------- 结果列表 ---------------- */
.merchant-item {
  display: flex;
  align-items: center;
  gap: var(--wm-space-3);
  min-height: var(--wm-tap-min);
  padding: var(--wm-space-3) 0;
  border-bottom: 1px solid var(--wm-border);
  cursor: pointer;
}

.merchant-item:first-child {
  padding-top: 0;
}

.merchant-item:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.merchant-body {
  flex: 1;
  min-width: 0;
}

.merchant-name {
  display: flex;
  align-items: center;
  gap: var(--wm-space-2);
  min-width: 0;
}

.merchant-title {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--wm-font-lg);
  font-weight: 600;
  color: var(--wm-text-1);
}

.merchant-meta {
  display: flex;
  align-items: center;
  gap: var(--wm-space-1);
  margin-top: var(--wm-space-1);
  font-size: var(--wm-font-sm);
  color: var(--wm-text-3);
}

.meta-icon {
  color: var(--wm-primary);
}

.meta-dot {
  color: var(--wm-text-4);
}

.item-arrow {
  flex-shrink: 0;
  color: var(--wm-text-4);
}

.dish-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--wm-space-3);
  min-height: var(--wm-tap-min);
  padding: var(--wm-space-3) 0;
  border-bottom: 1px solid var(--wm-border);
  cursor: pointer;
}

.dish-item:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.search-loading {
  padding: 28px 0;
  display: flex;
  justify-content: center;
}

.dish-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--wm-font-md);
  color: var(--wm-text-2);
}
</style>
