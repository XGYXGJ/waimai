/**
 * 「小饿外卖」四端统一品牌矢量 Logo 体系（Apple Squircle + 美食餐盖/微笑托盘 + 角色主题色）
 * 零外部依赖，支持任意尺寸无损缩放，自动生成独立 gradient id 避免同页多处渲染冲突。
 */
export type BrandVariant = 'user' | 'merchant' | 'rider' | 'admin';

export interface BrandMeta {
  name: string;
  sub: string;
  from: string;
  to: string;
  accent: string;
  shadow: string;
}

export const BRAND_THEMES: Record<BrandVariant, BrandMeta> = {
  user: {
    name: '小饿外卖',
    sub: 'AI 智选 · 极速送达',
    from: '#FF7038',
    to: '#FF2E4D',
    accent: '#FFE566',
    shadow: 'rgba(255, 59, 68, 0.30)',
  },
  merchant: {
    name: '小饿商户',
    sub: 'Merchant Studio',
    from: '#FF922B',
    to: '#EA580C',
    accent: '#FEF08A',
    shadow: 'rgba(234, 88, 12, 0.28)',
  },
  rider: {
    name: '小饿骑手',
    sub: '智能派单 · 极速履约',
    from: '#0EA5E9',
    to: '#2563EB',
    accent: '#FDE047',
    shadow: 'rgba(37, 99, 235, 0.28)',
  },
  admin: {
    name: '小饿智控',
    sub: 'Admin Console',
    from: '#4F46E5',
    to: '#7C3AED',
    accent: '#67E8F9',
    shadow: 'rgba(79, 70, 229, 0.28)',
  },
};

let seq = 0;

/**
 * 返回可直接通过 v-html 挂载的高清内联 SVG 字符串。
 */
export function buildBrandLogoSvg(variant: BrandVariant = 'user', size = 48): string {
  const theme = BRAND_THEMES[variant] || BRAND_THEMES.user;
  const uid = `wm-${variant}-${++seq}`;

  // 角色专属点缀图形（右上角活力徽记）
  const badgeMark =
    variant === 'rider'
      ? `<!-- 骑手极速风纹 + 闪电 -->
         <path d="M16 40 H25 M13 48 H21" stroke="#FFFFFF" stroke-opacity="0.72" stroke-width="3.2" stroke-linecap="round"/>
         <path d="M68 17 L61 29 H67.5 L64 39 L76 25 H69.5 Z" fill="${theme.accent}"/>`
      : variant === 'admin'
        ? `<!-- 管理端智能脉冲星标 -->
           <circle cx="71" cy="25" r="7.5" fill="${theme.accent}" fill-opacity="0.24"/>
           <path d="M71 19 L72.7 23.3 L77 25 L72.7 26.7 L71 31 L69.3 26.7 L65 25 L69.3 23.3 Z" fill="${theme.accent}"/>`
        : variant === 'merchant'
          ? `<!-- 商户端品质星芒 -->
             <path d="M71 17 L73.2 22.8 L79 25 L73.2 27.2 L71 33 L68.8 27.2 L63 25 L68.8 22.8 Z" fill="${theme.accent}"/>`
          : `<!-- 用户端热气 + 闪电鲜味星 -->
             <path d="M40 24 C40 20 43.5 19.5 43.5 16" stroke="#FFFFFF" stroke-opacity="0.88" stroke-width="3" stroke-linecap="round" fill="none"/>
             <path d="M51 22 C51 18 54.5 17.5 54.5 14" stroke="#FFFFFF" stroke-opacity="0.75" stroke-width="3" stroke-linecap="round" fill="none"/>
             <path d="M71 18 L66 27 H71 L68 35 L77 24.5 H72 Z" fill="${theme.accent}"/>`;

  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 96 96" fill="none" role="img" aria-label="${theme.name}">
  <defs>
    <linearGradient id="${uid}-bg" x1="8" y1="6" x2="88" y2="92" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="${theme.from}"/>
      <stop offset="100%" stop-color="${theme.to}"/>
    </linearGradient>
    <radialGradient id="${uid}-sheen" cx="30%" cy="18%" r="65%">
      <stop offset="0%" stop-color="#FFFFFF" stop-opacity="0.34"/>
      <stop offset="100%" stop-color="#FFFFFF" stop-opacity="0"/>
    </radialGradient>
    <linearGradient id="${uid}-dome" x1="24" y1="30" x2="72" y2="66" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#FFFFFF"/>
      <stop offset="100%" stop-color="#FFF5F2" stop-opacity="0.93"/>
    </linearGradient>
  </defs>
  <!-- Apple Squircle 底板 -->
  <rect x="2" y="2" width="92" height="92" rx="23" fill="url(#${uid}-bg)"/>
  <rect x="2" y="2" width="92" height="92" rx="23" fill="url(#${uid}-sheen)"/>
  <rect x="3" y="3" width="90" height="90" rx="22" stroke="#FFFFFF" stroke-opacity="0.22" stroke-width="1.5"/>

  ${badgeMark}

  <!-- 餐盖顶钮 -->
  <circle cx="48" cy="31.5" r="4.5" fill="#FFFFFF"/>
  <!-- 极简弧面美食餐盖 -->
  <path d="M23 58 C23 43.2 34.2 34 48 34 C61.8 34 73 43.2 73 58 Z" fill="url(#${uid}-dome)"/>
  <!-- 餐盖柔和玻璃高光弧 -->
  <path d="M31.5 52 C33.5 44.5 39.2 40.5 46 39.8" stroke="${theme.from}" stroke-opacity="0.30" stroke-width="3.2" stroke-linecap="round"/>
  <!-- 托盘底线 -->
  <rect x="18" y="61" width="60" height="5.5" rx="2.75" fill="#FFFFFF"/>
  <!-- 品牌微笑托弧（传达愉悦用餐体验） -->
  <path d="M32 72.5 Q48 80.5 64 72.5" stroke="#FFFFFF" stroke-opacity="0.92" stroke-width="4" stroke-linecap="round" fill="none"/>
</svg>`;
}
