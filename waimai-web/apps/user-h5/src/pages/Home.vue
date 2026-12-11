<template>
  <div class="home">
    <!-- 顶部 Apple 毛玻璃导航头：定位胶囊 + iOS 搜索框 -->
    <header class="apple-nav">
      <div class="nav-top">
        <div class="nav-left">
          <span class="nav-brand-logo" v-html="brandLogoSvg" aria-hidden="true"></span>
          <button class="loc-pill pressable" type="button" @click="goLocation">
            <van-icon name="location" size="15" class="loc-pin" />
            <span class="loc-text">{{ locationText }}</span>
            <van-icon name="arrow-down" size="11" class="loc-caret" />
          </button>
        </div>
        <div class="nav-actions">
          <button class="icon-btn pressable" type="button" aria-label="刷新定位" @click.stop="refreshLocation">
            <van-icon name="replay" size="15" />
          </button>
          <button class="icon-btn pressable" type="button" aria-label="手动设置位置" @click.stop="goLocation">
            <van-icon name="edit" size="15" />
          </button>
        </div>
      </div>

      <div class="search-wrap">
        <div class="ios-search">
          <van-icon name="search" size="15" class="search-icon" />
          <input
            v-model="keyword"
            class="search-input"
            type="search"
            placeholder="搜索附近商家、招牌菜品"
            @keyup.enter="goSearch"
          />
          <button v-if="keyword" class="search-clear" type="button" @click="keyword = ''">
            <van-icon name="clear" size="14" />
          </button>
          <button class="search-go pressable" type="button" @click="goSearch">搜索</button>
        </div>
      </div>
    </header>

    <!-- 分类入口：Apple Squircle 柔色图标行 -->
    <nav class="cats no-scrollbar" v-if="categories.length" aria-label="商家分类">
      <button
        class="cat-item pressable"
        :class="{ active: categoryId === undefined }"
        type="button"
        @click="filterCategory(undefined)"
      >
        <span class="cat-squircle cat-squircle--all">
          <van-icon name="apps-o" size="20" />
        </span>
        <span class="cat-label">全部</span>
      </button>
      <button
        v-for="(c, idx) in categories"
        :key="c.id"
        class="cat-item pressable"
        :class="{ active: categoryId === c.id }"
        type="button"
        @click="filterCategory(c.id)"
      >
        <span class="cat-squircle" :class="`cat-tone--${idx % 5}`">
          <van-icon :name="c.icon || 'shop-o'" size="20" />
        </span>
        <span class="cat-label">{{ c.name }}</span>
      </button>
    </nav>

    <main class="feed">
      <!-- 卡片 1：仿参考图「爆品团 / AI 每日精选」双层大卡片 -->
      <section class="feed-card promo-card" v-if="recommends.length || recLoading">
        <div class="card-head">
          <div class="brand-tile brand-tile--promo">
            <div class="brand-tile-top">
              <span class="brand-tile-word">AI 精选</span>
            </div>
            <div class="brand-tile-foot">超值外卖</div>
          </div>

          <div class="head-meta">
            <h2 class="head-title">免凑单挑好味，AI 严选一口价！</h2>
            <div class="head-subrow">
              <span class="meta-text">月售热榜 · 1份可送 · <em class="meta-accent">智能匹配</em></span>
              <span class="meta-eta">最快25分钟送达</span>
            </div>
            <div class="pill-row">
              <span class="amber-pill"><van-icon name="good-job" size="11" /> 同品质好价</span>
              <span class="amber-pill">{{ recDegraded ? '全城热销榜' : 'AI 口味严选' }}</span>
            </div>
            <div class="outline-row">
              <span class="red-outline-tag">领券加倍省</span>
              <span class="red-outline-tag">口碑高分</span>
              <span class="red-outline-tag">极速配送</span>
            </div>
          </div>
        </div>

        <!-- 骨架屏 -->
        <div class="shelf no-scrollbar" v-if="recLoading">
          <div class="dish-tile skeleton-tile" v-for="i in 4" :key="i">
            <van-skeleton :row="3" :row-width="['100%','80%','55%']" />
          </div>
        </div>

        <!-- 底部横向货架：左侧「官方补贴 / 领券」竖卡 + AI 推荐菜品横向滑条 -->
        <div class="shelf no-scrollbar" v-else>
          <article class="promo-pillar pressable" @click="$router.push('/coupon-hall')">
            <div class="promo-pillar-body">
              <span class="promo-pillar-big">领券<br />补贴</span>
            </div>
            <div class="promo-pillar-foot">爆品好货</div>
          </article>

          <article
            class="dish-tile pressable"
            v-for="r in recommends"
            :key="r.dishId"
            @click="clickRecommend(r)"
          >
            <div class="dish-thumb" :style="thumbStyle(r.image, r.dishId)">
              <span v-if="!r.image" class="thumb-initial">{{ (r.dishName || '菜')[0] }}</span>
              <span class="thumb-badge" :class="`badge--${(r.source || 'hot').toLowerCase()}`">
                {{ sourceLabel(r.source) }}
              </span>
              <span class="thumb-caption">{{ r.reason || r.merchantName || '近期热门' }}</span>
            </div>
            <h3 class="dish-name">{{ r.dishName }}</h3>
            <div class="dish-price-row">
              <div class="dish-price-group">
                <span class="price dish-price">{{ formatPrice(r.price) }}</span>
                <span class="price-note">一口价</span>
              </div>
              <button
                class="quick-add pressable"
                type="button"
                aria-label="加入购物车"
                @click.stop="quickAdd(r.dishId, r.dishName, r.merchantId, 'RECOMMEND', r.specsJson)"
              >
                <van-icon name="plus" size="12" />
              </button>
            </div>
          </article>
        </div>
      </section>

      <!-- 本周星选（竞价大厅展示位：精致 Apple 紧凑条） -->
      <section class="star-strip" v-if="winners.length">
        <div class="strip-head">
          <span class="strip-title">
            <van-icon name="medal" size="14" class="strip-icon" />
            本周星选
          </span>
          <span class="strip-sub">竞价优选门店</span>
        </div>
        <div class="star-row no-scrollbar">
          <article
            class="star-pill pressable"
            v-for="w in winners"
            :key="w.merchantId"
            @click="goMerchant(w.merchantId, 'STAR_HALL')"
          >
            <span class="star-rank" :class="`rank-${w.rank}`">TOP {{ w.rank }}</span>
            <div class="star-info">
              <div class="star-name">{{ w.shopName }}</div>
              <div class="star-meta">{{ w.rating || 4.8 }}分 · 月售{{ w.monthlySales || 0 }}</div>
            </div>
          </article>
        </div>
      </section>

      <!-- 筛选与排序分段条（Apple Segmented 风格） -->
      <div class="sort-bar">
        <h2 class="sort-heading">附近好店</h2>
        <div class="segmented">
          <button
            v-for="opt in sortItems"
            :key="opt.key"
            type="button"
            class="seg-btn"
            :class="{ active: sortType === opt.key }"
            @click="selectSort(opt.key)"
          >{{ opt.label }}</button>
        </div>
      </div>

      <!-- 骨架屏 -->
      <div v-if="loading" class="feed-card">
        <van-skeleton title avatar :row="4" />
      </div>

      <!-- 卡片 2：仿参考图「尊宝比萨」商家双层信息流卡片（含真实菜品横向加购） -->
      <div class="merchant-grid" v-else>
        <article
          class="feed-card merchant-card"
          v-for="(m, idx) in merchants"
          :key="m.id"
          @click="openMerchantCard(m, idx)"
        >
          <!-- 上半部：商家头像 + 完整经营/评价/优惠标签 -->
          <div class="card-head">
            <div class="merchant-avatar" :style="thumbStyle(m.logo || m.cover, m.id)">
              <span v-if="!m.logo && !m.cover" class="avatar-letter">{{ (m.shopName || '店')[0] }}</span>
              <span class="corner-flag" :class="m.isAd ? 'corner-flag--ad' : 'corner-flag--brand'">
                {{ m.isAd ? '广告' : (isWinner(m.id) ? '星选' : '品牌') }}
              </span>
            </div>

            <div class="head-meta">
              <div class="merchant-title-row">
                <span class="promo-tag" :class="m.isAd ? 'promo-tag--ad' : ''">
                  {{ m.isAd ? '精选推广' : '好味好价' }}
                </span>
                <h3 class="head-title merchant-name">{{ m.shopName }}</h3>
                <span class="delivery-chip">平台专送</span>
              </div>

              <div class="head-subrow">
                <span class="meta-text">
                  月售{{ salesText(m.monthlySales) }} · 起送¥{{ trimMoney(m.minOrderAmount) }} · 配送约¥{{ trimMoney(m.deliveryFee) }}
                </span>
                <span class="meta-eta">
                  {{ m.etaMinutes || 28 }}分钟<template v-if="m.distanceKm"> · {{ m.distanceKm }}km</template>
                </span>
              </div>

              <div class="pill-row">
                <span class="rating-score">{{ Number(m.rating || 4.6).toFixed(1) }}分</span>
                <span class="amber-pill">
                  <van-icon name="good-job" size="11" />
                  {{ ratingBadge(m.rating) }}
                </span>
                <span class="amber-pill" v-if="m.deliveryRadiusKm">
                  配送范围 {{ m.deliveryRadiusKm }}km
                </span>
              </div>

              <div class="outline-row">
                <span class="mint-tag">堂食严选</span>
                <span class="gray-tag" v-if="m.categoryName">{{ m.categoryName }}</span>
                <span
                  class="red-outline-tag"
                  v-for="fr in parseFullReduction(m.fullReductionJson).slice(0, 2)"
                  :key="fr"
                >
                  {{ fr }}
                </span>
                <span
                  class="red-outline-tag coupon-tag"
                  v-for="c in (m.coupons || []).slice(0, 2)"
                  :key="c.id"
                >
                  <van-icon name="coupon-o" size="11" />
                  {{ couponShortText(c) }}
                </span>
              </div>
            </div>
          </div>

          <!-- 下半部：横向菜品预览货架（带店铺红包竖卡 + 真实菜品一键 + 加购） -->
          <div class="shelf no-scrollbar" v-if="m.previewDishes && m.previewDishes.length">
            <!-- 若商家有生效优惠券，左侧渲染仿「超级吃货卡」暖金红包竖卡 -->
            <div
              class="coupon-pillar pressable"
              v-if="m.coupons && m.coupons.length"
              @click.stop="goMerchant(m.id, m.isAd ? 'SEARCH_AD' : 'HOME_HALL')"
            >
              <span class="coupon-pillar-top">
                <van-icon name="diamond" size="10" /> 店铺红包
              </span>
              <div class="coupon-pillar-val" v-if="isDiscountCoupon(m.coupons[0])">
                {{ (Number(m.coupons[0].discountRate) * 10).toFixed(1) }}<span class="coupon-yuan">折</span>
              </div>
              <div class="coupon-pillar-val" v-else>
                <span class="coupon-yuan">¥</span>{{ trimMoney(m.coupons[0].discountAmount || 5) }}
              </div>
              <div class="coupon-pillar-desc">
                满{{ trimMoney(m.coupons[0].thresholdAmount || 20) }}可用
              </div>
              <div class="coupon-pillar-btn">进店领券 ›</div>
            </div>

            <div
              class="dish-tile pressable"
              v-for="dish in m.previewDishes"
              :key="dish.id"
              @click.stop="goMerchant(m.id, m.isAd ? 'SEARCH_AD' : 'HOME_HALL')"
            >
              <div class="dish-thumb" :style="thumbStyle(dish.image, dish.id)">
                <span v-if="!dish.image" class="thumb-initial">{{ (dish.name || '菜')[0] }}</span>
                <span class="thumb-badge" :class="dish.isRecommend === 1 ? 'badge--sign' : 'badge--hot'">
                  {{ dish.isRecommend === 1 ? '招牌' : '热销' }}
                </span>
                <span class="thumb-caption">{{ dishSubtitle(dish) }}</span>
              </div>
              <h4 class="dish-name">{{ dish.name }}</h4>
              <div class="dish-price-row">
                <span class="price dish-price">{{ formatPrice(dish.price) }}</span>
                <button
                  class="quick-add pressable"
                  type="button"
                  aria-label="加入购物车"
                  @click.stop="quickAdd(dish.id, dish.name, m.id, m.isAd ? 'SEARCH_AD' : 'HOME_HALL', dish.specsJson)"
                >
                  <van-icon name="plus" size="12" />
                </button>
              </div>
            </div>
          </div>
        </article>
      </div>

      <van-empty v-if="!loading && !merchants.length" :description="emptyDesc" />
    </main>

    <!-- Apple 毛玻璃悬浮购物车胶囊 -->
    <button class="cart-pill pressable" type="button" aria-label="去购物车结算" @click="goCart">
      <van-badge :content="cartBadge" :show-zero="false" :offset="[-1, 2]">
        <van-icon name="shopping-cart" size="20" />
      </van-badge>
      <span class="cart-pill-text">购物车</span>
    </button>

    <!-- 口味偏好问卷 Sheet（Apple Bottom Sheet 样式） -->
    <van-popup v-model:show="showPreference" position="bottom" round :style="{ maxHeight: '72vh' }">
      <div class="pref-sheet">
        <div class="sheet-handle"></div>
        <h3 class="pref-title">选择你偏好的口味</h3>
        <p class="pref-sub">AI 将结合你的偏好实时调整首页推荐排序</p>
        <div class="pref-tags">
          <button
            v-for="tag in prefOptions"
            :key="tag"
            class="pref-tag pressable"
            :class="{ active: selectedPref.has(tag) }"
            type="button"
            @click="togglePref(tag)"
          >{{ tag }}</button>
        </div>
        <van-button
          block type="primary" color="var(--wm-primary)" round class="pref-confirm"
          :disabled="selectedPref.size === 0"
          @click="submitPreference"
        >完成设置</van-button>
        <van-button block plain round class="pref-skip" @click="skipPreference">
          暂不设置
        </van-button>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, computed } from 'vue';
import { useRouter } from 'vue-router';
import { showToast } from 'vant';
import {
  apiHome,
  apiMerchantList,
  apiDailyRecommend,
  apiRecommendPreference,
  apiRecommendFeedback,
  apiHallWinners,
  apiAdClick,
  apiSaveSearch,
  apiCartList,
  apiCartAdd,
} from '@/api';
import { getSavedLocation, setSavedLocation, locationLabel, buildBrandLogoSvg, convertWgs84ToGcj02 } from '@waimai/shared';
import type { RecommendItem } from '@waimai/shared';
import { trackImpressions, trackTrafficEvent, rememberShopSource, type TrafficSource } from '@/utils/traffic';

const brandLogoSvg = buildBrandLogoSvg('user', 30);

const router = useRouter();
const keyword = ref('');

const cartCount = ref(0);
const cartBadge = computed(() => (cartCount.value > 99 ? '99+' : String(cartCount.value)));

const recLoading = ref(true);
const recDegraded = ref(false);

const showPreference = ref(false);
const selectedPref = ref(new Set<string>());
const prefOptions = ['辣', '不辣', '川菜', '粤菜', '快餐', '甜品', '烧烤', '火锅', '面食', '日料', '健康轻食', '夜宵'];

const cachedLocation = getSavedLocation();
const lng = ref<number | undefined>(cachedLocation?.lng);
const lat = ref<number | undefined>(cachedLocation?.lat);
const locationText = ref(cachedLocation ? locationLabel(cachedLocation) : '定位中...');

const categories = ref<any[]>([]);
const recommends = ref<RecommendItem[]>([]);
const winners = ref<any[]>([]);
const merchants = ref<any[]>([]);
const loading = ref(true);
const sortType = ref('综合');
const categoryId = ref<number | undefined>();

const sortItems = [
  { key: '综合', label: '综合' },
  { key: 'sales', label: '销量' },
  { key: 'rating', label: '口碑' },
  { key: 'distance', label: '距离' },
];

const emptyDesc = computed(() =>
  lng.value && lat.value
    ? '当前位置附近没有可配送商家，可点击右上角刷新或切换定位'
    : '暂无商家'
);

const FALLBACK_GRADIENTS = [
  'linear-gradient(135deg, #fff1eb 0%, #ffd8c2 100%)',
  'linear-gradient(135deg, #fff5e1 0%, #ffe0a3 100%)',
  'linear-gradient(135deg, #f0f7ff 0%, #d2e7ff 100%)',
  'linear-gradient(135deg, #eefaf2 0%, #c8efd5 100%)',
  'linear-gradient(135deg, #fdf0f6 0%, #fad4e6 100%)',
];

function thumbStyle(img?: string, seed = 0) {
  if (img) {
    return { backgroundImage: `url(${img})`, backgroundSize: 'cover', backgroundPosition: 'center' };
  }
  return { background: FALLBACK_GRADIENTS[Math.abs(Number(seed || 0)) % FALLBACK_GRADIENTS.length] };
}

function isWinner(merchantId: number) {
  return winners.value.some((w) => Number(w.merchantId) === Number(merchantId));
}

function salesText(sales?: number) {
  const n = Number(sales || 0);
  if (n >= 1000) return `${Math.floor(n / 100) * 100}+`;
  return String(n);
}

function trimMoney(v: any) {
  const num = Number(v || 0);
  return Number.isInteger(num) ? String(num) : num.toFixed(1);
}

function formatPrice(v: any) {
  const num = Number(v || 0);
  return Number.isInteger(num) ? String(num) : num.toFixed(1);
}

function ratingBadge(rating?: number) {
  const r = Number(rating || 4.6);
  if (r >= 4.8) return '近期百人好评';
  if (r >= 4.5) return '食客口碑优选';
  return '品质稳定好店';
}

function isDiscountCoupon(c: any): boolean {
  return (Number(c?.type) === 2 || c?.type === 'DISCOUNT') && Number(c?.discountRate) > 0;
}

function couponShortText(c: any) {
  if (isDiscountCoupon(c)) {
    return `${(Number(c.discountRate) * 10).toFixed(1)}折券`;
  }
  if (c.discountAmount) {
    return `满${trimMoney(c.thresholdAmount)}减${trimMoney(c.discountAmount)}`;
  }
  return c.name || '店铺红包';
}

function parseFullReduction(raw?: string): string[] {
  if (!raw) return [];
  try {
    const arr = JSON.parse(String(raw));
    if (!Array.isArray(arr)) return [];
    return arr
      .filter((x: any) => Number(x.threshold) > 0 && Number(x.reduce) > 0)
      .sort((a: any, b: any) => Number(a.threshold) - Number(b.threshold))
      .map((x: any) => `满${trimMoney(x.threshold)}减${trimMoney(x.reduce)}`);
  } catch {
    return [];
  }
}

function dishSubtitle(dish: any) {
  if (dish.tags) {
    const first = String(dish.tags).split(/[,，]/)[0]?.trim();
    if (first) return first;
  }
  return `月售 ${dish.monthlySales || 0}`;
}

function sourceLabel(source?: string): string {
  const map: Record<string, string> = {
    USERCF: '猜你喜欢',
    ITEMCF: '常一起点',
    TAG: '口味匹配',
    HOT: '热销',
    GEO: '附近热卖',
  };
  return map[source || ''] || '推荐';
}

function togglePref(tag: string) {
  if (selectedPref.value.has(tag)) selectedPref.value.delete(tag);
  else selectedPref.value.add(tag);
  selectedPref.value = new Set(selectedPref.value);
}

async function submitPreference() {
  try {
    const tags = [...selectedPref.value];
    await apiRecommendPreference(tags);
    localStorage.setItem('wm_pref_done', '1');
    showPreference.value = false;
    await loadRecommend();
  } catch {
    showPreference.value = false;
  }
}

async function loadCartCount() {
  try {
    const data: any = await apiCartList();
    const records: any[] = data?.records || [];
    cartCount.value = records.reduce((sum, r) => sum + Number(r.quantity || 0), 0);
  } catch {
    cartCount.value = 0;
  }
}

async function quickAdd(
  dishId: number,
  dishName?: string,
  mId?: number,
  source: TrafficSource = 'HOME_HALL',
  specsJson?: string,
) {
  // 多规格菜品引导进店选规格，避免绕过必选规格
  if (specsJson) {
    try {
      const parsed = JSON.parse(String(specsJson));
      if (Array.isArray(parsed) && parsed.length > 0 && mId) {
        showToast('该菜品含多规格，请进店选择口味/份量');
        goMerchant(mId, source);
        return;
      }
    } catch { /* ignore */ }
  }
  try {
    await apiCartAdd(dishId, 1);
    cartCount.value += 1;
    if (mId) {
      rememberShopSource(mId, source);
      trackTrafficEvent({ merchantId: mId, eventType: 'CART_ADD', source, dishId });
    }
    showToast({ message: `已加购「${dishName || '菜品'}」`, position: 'bottom' });
  } catch (e: any) {
    showToast(e?.message || '加购失败，请进店查看');
  }
}

function goCart() {
  router.push('/cart');
}

function selectSort(key: string) {
  if (sortType.value === key) return;
  sortType.value = key;
  loadMerchants();
}

function skipPreference() {
  sessionStorage.setItem('wm_pref_skip', '1');
  showPreference.value = false;
}

function goSearch() {
  const k = keyword.value.trim();
  if (k) {
    apiSaveSearch(k);
    router.push({ path: '/search', query: { keyword: k } });
  } else {
    router.push('/search');
  }
}

function filterCategory(id?: number) {
  categoryId.value = id;
  loadMerchants();
}

function goMerchant(id: number, source: TrafficSource = 'HOME_HALL') {
  router.push({ path: `/merchant/${id}`, query: { source } });
}

function openMerchantCard(m: any, idx: number) {
  if (m?.isAd && m?.adCampaignId) {
    apiAdClick(Number(m.adCampaignId), idx + 1).catch(() => {});
  }
  goMerchant(m.id, m?.isAd ? 'SEARCH_AD' : 'HOME_HALL');
}

function goLocation() {
  router.push('/location');
}

async function loadHome() {
  try {
    const data: any = await apiHome(lng.value, lat.value);
    categories.value = data.categories || [];
    merchants.value = data.merchants || [];
    trackImpressions(
      merchants.value.map((m: any) => ({
        merchantId: m.id,
        source: m.isAd ? 'SEARCH_AD' : 'HOME_HALL',
      }))
    );
  } catch (e: any) {
    showToast(e.message);
  } finally {
    loading.value = false;
  }
}

async function loadMerchants() {
  loading.value = true;
  try {
    const data: any = await apiMerchantList({
      lng: lng.value,
      lat: lat.value,
      categoryId: categoryId.value,
      sort: sortType.value,
    });
    merchants.value = data.records || [];
    trackImpressions(
      merchants.value.map((m: any) => ({
        merchantId: m.id,
        source: m.isAd ? 'SEARCH_AD' : 'HOME_HALL',
      }))
    );
  } catch (e: any) {
    showToast(e.message);
  } finally {
    loading.value = false;
  }
}

async function loadRecommend() {
  recLoading.value = true;
  try {
    const data: any = await apiDailyRecommend(lng.value, lat.value);
    recommends.value = data.items || [];
    recDegraded.value = !!data.degraded;
    trackImpressions(
      recommends.value
        .filter((r: any) => r.merchantId)
        .map((r: any) => ({ merchantId: r.merchantId, source: 'RECOMMEND' as TrafficSource }))
    );
  } catch {
    recommends.value = [];
  } finally {
    recLoading.value = false;
  }
}

function clickRecommend(r: any) {
  if (r.logId) {
    apiRecommendFeedback(r.logId, 'click').catch(() => {});
  }
  goMerchant(r.merchantId, 'RECOMMEND');
}

async function loadWinners() {
  try {
    const data: any = await apiHallWinners();
    winners.value = data || [];
    trackImpressions(
      winners.value
        .filter((w: any) => w.merchantId)
        .map((w: any) => ({ merchantId: w.merchantId, source: 'STAR_HALL' as TrafficSource }))
    );
  } catch {
    winners.value = [];
  }
}

function locate(manual = false) {
  if (!navigator.geolocation) {
    const saved = getSavedLocation();
    locationText.value = saved ? locationLabel(saved) : '未定位（点击设置）';
    if (manual) showToast('当前浏览器不支持定位，请手动设置');
    if (!saved) {
      loadHome();
      loadRecommend();
    }
    return;
  }
  if (manual) showToast('正在刷新定位...');
  navigator.geolocation.getCurrentPosition(
    async (pos) => {
      const gcj = await convertWgs84ToGcj02(pos.coords.longitude, pos.coords.latitude);
      lng.value = gcj.lng;
      lat.value = gcj.lat;
      const saved = setSavedLocation({ lng: lng.value!, lat: lat.value! });
      locationText.value = locationLabel(saved);
      if (manual) showToast('定位已更新');
      loadHome();
      loadRecommend();
      loadWinners();
    },
    () => {
      const saved = getSavedLocation();
      locationText.value = saved ? locationLabel(saved) : '未定位（点击设置）';
      if (manual) showToast('定位失败，可点右上角手动设置');
      if (!saved) {
        loadHome();
        loadRecommend();
      }
    },
    { timeout: 5000 }
  );
}

function refreshLocation() {
  locate(true);
}

onMounted(() => {
  loadCartCount();
  loadWinners();
  if (cachedLocation) {
    loadHome();
    loadRecommend();
  } else {
    locate(false);
  }
  if (!localStorage.getItem('wm_pref_done') && !sessionStorage.getItem('wm_pref_skip')) {
    setTimeout(() => {
      if (!localStorage.getItem('wm_pref_done') && !sessionStorage.getItem('wm_pref_skip') && recommends.value.length > 0) {
        showPreference.value = true;
      }
    }, 1500);
  }
});
</script>

<style scoped>
.home {
  min-height: 100vh;
  padding-bottom: calc(82px + env(safe-area-inset-bottom));
  background: var(--wm-bg-page);
}

/* ==================== Apple 毛玻璃顶部导航 ==================== */
.apple-nav {
  position: sticky;
  top: 0;
  z-index: 30;
  padding: 10px 14px 10px;
  background: var(--wm-material-bg);
  backdrop-filter: var(--wm-material-blur);
  -webkit-backdrop-filter: var(--wm-material-blur);
  border-bottom: 0.5px solid var(--wm-hairline);
}

.nav-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.loc-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-width: 0;
  max-width: 72%;
  padding: 6px 10px 6px 8px;
  border: none;
  border-radius: var(--wm-radius-full);
  background: var(--wm-bg-fill);
  color: var(--wm-text-1);
  cursor: pointer;
}

.loc-pin {
  color: var(--wm-primary);
  flex-shrink: 0;
}

.loc-text {
  font-size: 14px;
  font-weight: 600;
  letter-spacing: -0.01em;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.loc-caret {
  color: var(--wm-text-3);
  flex-shrink: 0;
}

.nav-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.icon-btn {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  border: none;
  border-radius: var(--wm-radius-full);
  background: var(--wm-bg-fill);
  color: var(--wm-text-1);
  cursor: pointer;
}

.search-wrap {
  margin-top: 8px;
}

.ios-search {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 38px;
  padding: 0 4px 0 12px;
  border-radius: var(--wm-radius-full);
  background: var(--wm-bg-fill);
}

.search-icon {
  color: var(--wm-text-3);
  flex-shrink: 0;
}

.search-input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14px;
  color: var(--wm-text-1);
}

.search-input::placeholder {
  color: var(--wm-text-4);
}

.search-clear {
  border: none;
  background: transparent;
  color: var(--wm-text-4);
  padding: 4px;
  display: grid;
  place-items: center;
  cursor: pointer;
}

.search-go {
  height: 30px;
  padding: 0 14px;
  border: none;
  border-radius: var(--wm-radius-full);
  background: var(--wm-primary);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

/* ==================== 分类入口 ==================== */
.cats {
  display: flex;
  gap: 10px;
  overflow-x: auto;
  padding: 12px 14px 4px;
}

.cat-item {
  flex: 0 0 auto;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
  min-width: 54px;
  border: none;
  background: transparent;
  cursor: pointer;
}

.cat-squircle {
  width: 44px;
  height: 44px;
  border-radius: 13px;
  display: grid;
  place-items: center;
  background: var(--wm-bg-card);
  color: var(--wm-text-1);
  box-shadow: var(--wm-shadow-1);
  border: 0.5px solid var(--wm-hairline);
  transition: all 0.2s var(--wm-spring);
}

.cat-squircle--all {
  background: #fff2f0;
  color: var(--wm-primary);
}
.cat-tone--0 { background: #fff4e8; color: #e86c00; }
.cat-tone--1 { background: #eef6ff; color: #007aff; }
.cat-tone--2 { background: #eefaf2; color: #248a3d; }
.cat-tone--3 { background: #f5f0ff; color: #7c3aed; }
.cat-tone--4 { background: #fff0f3; color: #e11d48; }

.cat-item.active .cat-squircle {
  background: var(--wm-primary);
  color: #fff;
  box-shadow: var(--wm-shadow-primary);
  border-color: transparent;
}

.cat-label {
  font-size: 11px;
  color: var(--wm-text-2);
  font-weight: 500;
}

.cat-item.active .cat-label {
  color: var(--wm-primary);
  font-weight: 600;
}

/* ==================== 信息流主容器 ==================== */
.feed {
  padding: 10px 12px 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* 仿参考图 + Apple 分组卡片统一基底 */
.feed-card {
  background: var(--wm-bg-card);
  border-radius: 18px;
  padding: 13px 12px 14px;
  box-shadow: var(--wm-shadow-1);
  border: 0.5px solid var(--wm-hairline);
}

.card-head {
  display: flex;
  gap: 11px;
  align-items: flex-start;
}

/* 顶部爆品精选左侧圆角徽标 */
.brand-tile {
  flex: 0 0 68px;
  width: 68px;
  height: 68px;
  border-radius: 13px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  box-shadow: 0 2px 8px rgba(255, 59, 48, 0.16);
}

.brand-tile--promo {
  background: linear-gradient(160deg, #ffe9e6 0%, #ffd5ce 100%);
  border: 0.5px solid rgba(255, 59, 48, 0.18);
}

.brand-tile-top {
  flex: 1;
  display: grid;
  place-items: center;
}

.brand-tile-word {
  font-size: 15px;
  font-weight: 800;
  color: #1c1c1e;
  letter-spacing: -0.02em;
}

.brand-tile-foot {
  height: 22px;
  display: grid;
  place-items: center;
  background: linear-gradient(90deg, #ff2d55 0%, #ff3b30 100%);
  color: #fff;
  font-size: 10px;
  font-weight: 600;
}

/* 商家卡片左侧封面 + 品牌/星选角标 */
.merchant-avatar {
  position: relative;
  flex: 0 0 74px;
  width: 74px;
  height: 74px;
  border-radius: 13px;
  overflow: hidden;
  display: grid;
  place-items: center;
  border: 0.5px solid var(--wm-hairline);
}

.avatar-letter {
  font-size: 26px;
  font-weight: 700;
  color: rgba(28, 28, 30, 0.72);
}

.corner-flag {
  position: absolute;
  top: 0;
  left: 0;
  padding: 2px 6px;
  border-bottom-right-radius: 8px;
  font-size: 10px;
  font-weight: 700;
  line-height: 1.25;
}

.corner-flag--brand {
  background: linear-gradient(135deg, #2c241b 0%, #4a3a26 100%);
  color: #f7d794;
}

.corner-flag--ad {
  background: rgba(28, 28, 30, 0.72);
  color: #fff;
}

/* 右侧元信息列 */
.head-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.merchant-title-row {
  display: flex;
  align-items: center;
  gap: 5px;
  min-width: 0;
}

.promo-tag {
  flex-shrink: 0;
  padding: 1px 5px;
  border-radius: 5px;
  background: linear-gradient(90deg, #ff2d55 0%, #ff5147 100%);
  color: #fff;
  font-size: 10px;
  font-weight: 700;
}

.promo-tag--ad {
  background: linear-gradient(90deg, #ff9500 0%, #ff6b00 100%);
}

.head-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: var(--wm-text-1);
  letter-spacing: -0.02em;
  line-height: 1.25;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.merchant-name {
  flex: 1;
  min-width: 0;
}

.delivery-chip {
  flex-shrink: 0;
  padding: 1px 6px;
  border-radius: 5px;
  border: 0.5px solid rgba(0, 122, 255, 0.35);
  color: #007aff;
  background: rgba(0, 122, 255, 0.06);
  font-size: 10px;
  font-weight: 500;
}

.head-subrow {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  font-size: 12px;
  color: var(--wm-text-3);
  font-variant-numeric: tabular-nums;
}

.meta-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta-accent {
  font-style: normal;
  color: var(--wm-primary);
  font-weight: 600;
}

.meta-eta {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--wm-text-3);
}

/* 评分与口碑胶囊行 */
.pill-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
}

.rating-score {
  font-size: 13px;
  font-weight: 700;
  color: var(--wm-amber);
  font-variant-numeric: tabular-nums;
}

.amber-pill {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px 6px;
  border-radius: 5px;
  background: var(--wm-amber-bg);
  color: var(--wm-amber-text);
  font-size: 11px;
  font-weight: 500;
}

/* 细线标签行 */
.outline-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
}

.red-outline-tag {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 1px 6px;
  border-radius: 5px;
  border: 0.5px solid rgba(255, 59, 48, 0.32);
  color: #d93025;
  background: rgba(255, 59, 48, 0.04);
  font-size: 11px;
}

.mint-tag {
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--wm-mint-bg);
  color: var(--wm-mint-text);
  font-size: 11px;
  font-weight: 500;
}

.gray-tag {
  padding: 1px 6px;
  border-radius: 5px;
  border: 0.5px solid var(--wm-border);
  color: var(--wm-text-3);
  font-size: 11px;
}

/* ==================== 底部横向菜品货架（核心仿图区） ==================== */
.shelf {
  display: flex;
  gap: 9px;
  overflow-x: auto;
  margin-top: 11px;
  padding-bottom: 2px;
  scroll-snap-type: x proximity;
}

/* 顶部卡片左侧「领券补贴」竖卡 */
.promo-pillar {
  flex: 0 0 84px;
  width: 84px;
  border-radius: 12px;
  overflow: hidden;
  border: 1.5px solid #ff3b30;
  background: #fff;
  display: flex;
  flex-direction: column;
  cursor: pointer;
  scroll-snap-align: start;
}

.promo-pillar-body {
  flex: 1;
  display: grid;
  place-items: center;
  padding: 8px 4px;
  text-align: center;
}

.promo-pillar-big {
  font-size: 20px;
  font-weight: 800;
  line-height: 1.18;
  color: #ff3b30;
  letter-spacing: 0.02em;
}

.promo-pillar-foot {
  height: 30px;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #ff3b30 0%, #ff5b37 100%);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
}

/* 商家卡片左侧「店铺红包」暖金竖卡（仿超级吃货卡） */
.coupon-pillar {
  flex: 0 0 86px;
  width: 86px;
  border-radius: 12px;
  padding: 8px 6px 7px;
  background: linear-gradient(180deg, #fffaf0 0%, #ffeed1 100%);
  border: 0.5px solid rgba(217, 130, 43, 0.28);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  cursor: pointer;
  scroll-snap-align: start;
}

.coupon-pillar-top {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  font-size: 10px;
  font-weight: 600;
  color: #a15c13;
}

.coupon-pillar-val {
  font-size: 23px;
  font-weight: 800;
  color: #b85d00;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}

.coupon-yuan {
  font-size: 13px;
  font-weight: 700;
}

.coupon-pillar-desc {
  font-size: 10px;
  color: #8f6230;
}

.coupon-pillar-btn {
  width: 100%;
  text-align: center;
  padding: 4px 0;
  border-radius: 8px;
  background: #f6d59c;
  color: #7a3e00;
  font-size: 11px;
  font-weight: 700;
}

/* 横向单个菜品卡 */
.dish-tile {
  flex: 0 0 102px;
  width: 102px;
  display: flex;
  flex-direction: column;
  cursor: pointer;
  scroll-snap-align: start;
}

.skeleton-tile {
  padding: 6px;
}

.dish-thumb {
  position: relative;
  width: 102px;
  height: 102px;
  border-radius: 12px;
  overflow: hidden;
  display: grid;
  place-items: center;
  border: 0.5px solid var(--wm-hairline);
}

.thumb-initial {
  font-size: 28px;
  font-weight: 700;
  color: rgba(28, 28, 30, 0.45);
}

.thumb-badge {
  position: absolute;
  top: 5px;
  left: 5px;
  padding: 2px 5px;
  border-radius: 5px;
  font-size: 10px;
  font-weight: 700;
  color: #fff;
  background: rgba(255, 59, 48, 0.9);
  backdrop-filter: blur(6px);
}

.badge--sign { background: linear-gradient(90deg, #ff3b30, #ff6230); }
.badge--hot { background: rgba(235, 77, 75, 0.9); }
.badge--usercf { background: rgba(255, 149, 0, 0.92); }
.badge--itemcf { background: rgba(0, 122, 255, 0.88); }
.badge--tag { background: rgba(52, 199, 89, 0.9); }

.thumb-caption {
  position: absolute;
  left: 4px;
  right: 4px;
  bottom: 4px;
  padding: 2px 5px;
  border-radius: 6px;
  background: rgba(255, 248, 238, 0.92);
  backdrop-filter: blur(8px);
  color: #9e4f00;
  font-size: 10px;
  font-weight: 600;
  text-align: center;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dish-name {
  margin: 6px 0 3px;
  font-size: 13px;
  font-weight: 600;
  color: var(--wm-text-1);
  line-height: 1.25;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dish-price-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
}

.dish-price-group {
  display: flex;
  align-items: baseline;
  gap: 2px;
  min-width: 0;
}

.dish-price {
  font-size: 15px;
}

.price-note {
  font-size: 10px;
  color: var(--wm-primary);
  font-weight: 500;
}

.quick-add {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border: none;
  border-radius: 50%;
  background: var(--wm-primary);
  color: #fff;
  display: grid;
  place-items: center;
  cursor: pointer;
  box-shadow: 0 2px 6px rgba(255, 59, 48, 0.3);
}

/* ==================== 本周星选紧凑条 ==================== */
.star-strip {
  background: var(--wm-bg-card);
  border-radius: 16px;
  padding: 10px 12px;
  border: 0.5px solid var(--wm-hairline);
  box-shadow: var(--wm-shadow-1);
}

.strip-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.strip-title {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 14px;
  font-weight: 700;
  color: var(--wm-text-1);
}

.strip-icon {
  color: var(--wm-amber);
}

.strip-sub {
  font-size: 11px;
  color: var(--wm-text-3);
}

.star-row {
  display: flex;
  gap: 8px;
  overflow-x: auto;
}

.star-pill {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 12px;
  background: var(--wm-bg-page);
  cursor: pointer;
}

.star-rank {
  padding: 2px 6px;
  border-radius: 6px;
  font-size: 10px;
  font-weight: 800;
  color: #fff;
  background: #8e8e93;
}
.rank-1 { background: linear-gradient(135deg, #ff9500, #ff5e00); }
.rank-2 { background: linear-gradient(135deg, #8e8e93, #636366); }
.rank-3 { background: linear-gradient(135deg, #c68642, #9b5e21); }

.star-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--wm-text-1);
}

.star-meta {
  font-size: 11px;
  color: var(--wm-text-3);
  font-variant-numeric: tabular-nums;
}

/* ==================== Apple Segmented 排序栏 ==================== */
.sort-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 2px 2px 0;
}

.sort-heading {
  margin: 0;
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--wm-text-1);
}

.segmented {
  display: inline-flex;
  padding: 2px;
  border-radius: 10px;
  background: var(--wm-bg-fill);
}

.seg-btn {
  border: none;
  background: transparent;
  padding: 5px 10px;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 500;
  color: var(--wm-text-3);
  cursor: pointer;
  transition: all 0.2s var(--wm-spring);
}

.seg-btn.active {
  background: var(--wm-bg-card);
  color: var(--wm-text-1);
  font-weight: 600;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
}

.merchant-grid {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* ==================== 悬浮毛玻璃购物车胶囊 ==================== */
.cart-pill {
  position: fixed;
  right: 16px;
  bottom: calc(68px + env(safe-area-inset-bottom));
  z-index: 25;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 44px;
  padding: 0 16px 0 14px;
  border: 0.5px solid rgba(255, 255, 255, 0.25);
  border-radius: var(--wm-radius-full);
  background: rgba(28, 28, 30, 0.88);
  backdrop-filter: var(--wm-material-blur);
  -webkit-backdrop-filter: var(--wm-material-blur);
  color: #fff;
  box-shadow: var(--wm-shadow-3);
  cursor: pointer;
}

.cart-pill-text {
  font-size: 13px;
  font-weight: 600;
}

/* ==================== Apple 口味偏好 Sheet ==================== */
.pref-sheet {
  padding: 10px 20px 24px;
}

.sheet-handle {
  width: 36px;
  height: 5px;
  border-radius: 999px;
  background: rgba(60, 60, 67, 0.22);
  margin: 0 auto 14px;
}

.pref-title {
  font-size: 19px;
  font-weight: 700;
  color: var(--wm-text-1);
  letter-spacing: -0.02em;
}

.pref-sub {
  margin-top: 4px;
  font-size: 13px;
  color: var(--wm-text-3);
}

.pref-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 16px 0 20px;
}

.pref-tag {
  padding: 7px 14px;
  border-radius: var(--wm-radius-full);
  border: 0.5px solid var(--wm-border);
  background: var(--wm-bg-page);
  color: var(--wm-text-2);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
}

.pref-tag.active {
  background: var(--wm-primary-50);
  border-color: var(--wm-primary);
  color: var(--wm-primary);
  font-weight: 600;
}

.pref-confirm {
  margin-bottom: 10px;
}

/* ==================== 桌面端响应式（>= 768px） ==================== */
@media (min-width: 768px) {
  .apple-nav {
    border-radius: 0 0 20px 20px;
    padding: 14px 20px;
  }

  .feed {
    padding: 14px 20px 0;
  }

  .merchant-grid {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 14px;
  }

  .cart-pill {
    right: max(20px, calc(50% - 540px));
  }
}
.nav-left {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
}

.nav-brand-logo {
  flex: 0 0 auto;
  width: 30px;
  height: 30px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  filter: drop-shadow(0 3px 8px rgba(255, 59, 68, 0.24));
}
</style>
