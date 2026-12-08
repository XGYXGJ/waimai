// 坐标工具（Haversine 距离 + WGS-84 → GCJ-02 高德火星坐标系纠偏）

const PI = Math.PI;
const EARTH_A = 6378245.0;
const EARTH_EE = 0.00669342162296594323;

function outOfChina(lng: number, lat: number): boolean {
  return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271;
}

function transformLat(x: number, y: number): number {
  let ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x));
  ret += ((20.0 * Math.sin(6.0 * x * PI) + 20.0 * Math.sin(2.0 * x * PI)) * 2.0) / 3.0;
  ret += ((20.0 * Math.sin(y * PI) + 40.0 * Math.sin((y / 3.0) * PI)) * 2.0) / 3.0;
  ret += ((160.0 * Math.sin((y / 12.0) * PI) + 320.0 * Math.sin((y * PI) / 30.0)) * 2.0) / 3.0;
  return ret;
}

function transformLng(x: number, y: number): number {
  let ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x));
  ret += ((20.0 * Math.sin(6.0 * x * PI) + 20.0 * Math.sin(2.0 * x * PI)) * 2.0) / 3.0;
  ret += ((20.0 * Math.sin(x * PI) + 40.0 * Math.sin((x / 3.0) * PI)) * 2.0) / 3.0;
  ret += ((150.0 * Math.sin((x / 12.0) * PI) + 300.0 * Math.sin((x / 30.0) * PI)) * 2.0) / 3.0;
  return ret;
}

/**
 * 将浏览器原生 navigator.geolocation 返回的 WGS-84 坐标转换为高德地图使用的 GCJ-02 坐标，
 * 消除中国大陆约 300~600 米的坐标系偏移。
 */
export function wgs84ToGcj02(lng: number, lat: number): { lng: number; lat: number } {
  if (outOfChina(lng, lat)) return { lng, lat };
  let dLat = transformLat(lng - 105.0, lat - 35.0);
  let dLng = transformLng(lng - 105.0, lat - 35.0);
  const radLat = (lat / 180.0) * PI;
  let magic = Math.sin(radLat);
  magic = 1 - EARTH_EE * magic * magic;
  const sqrtMagic = Math.sqrt(magic);
  dLat = (dLat * 180.0) / (((EARTH_A * (1 - EARTH_EE)) / (magic * sqrtMagic)) * PI);
  dLng = (dLng * 180.0) / ((EARTH_A / sqrtMagic) * Math.cos(radLat) * PI);
  return { lng: lng + dLng, lat: lat + dLat };
}

/**
 * 优先调用高德官方 AMap.convertFrom('gps') 执行高精度坐标纠偏（消除本地近似公式几米级残差），
 * 当 AMap 未加载、未配置或 1.5s 超时时自动回退到本地 wgs84ToGcj02。
 */
export function convertWgs84ToGcj02(lng: number, lat: number): Promise<{ lng: number; lat: number }> {
  const fallback = wgs84ToGcj02(lng, lat);
  const AMap = (globalThis as any).AMap;
  if (!AMap || typeof AMap.convertFrom !== 'function' || outOfChina(lng, lat)) {
    return Promise.resolve(fallback);
  }
  return new Promise((resolve) => {
    let settled = false;
    const timer = globalThis.setTimeout(() => {
      if (!settled) {
        settled = true;
        resolve(fallback);
      }
    }, 1500);
    try {
      AMap.convertFrom([lng, lat], 'gps', (status: string, result: any) => {
        if (settled) return;
        settled = true;
        globalThis.clearTimeout(timer);
        const pt = result?.locations?.[0];
        if (status === 'complete' && result?.info === 'ok' && pt) {
          const cLng = typeof pt.getLng === 'function' ? pt.getLng() : Number(pt.lng);
          const cLat = typeof pt.getLat === 'function' ? pt.getLat() : Number(pt.lat);
          if (Number.isFinite(cLng) && Number.isFinite(cLat)) {
            resolve({ lng: cLng, lat: cLat });
            return;
          }
        }
        resolve(fallback);
      });
    } catch {
      if (!settled) {
        settled = true;
        globalThis.clearTimeout(timer);
        resolve(fallback);
      }
    }
  });
}

export function distanceKm(lng1: number, lat1: number, lng2: number, lat2: number): number {
  const R = 6371;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
  return 2 * R * Math.asin(Math.min(1, Math.sqrt(a)));
}

function toRad(deg: number): number {
  return (deg * Math.PI) / 180;
}

export function formatDistance(km: number): string {
  if (km < 1) return `${Math.round(km * 1000)}m`;
  return `${km.toFixed(1)}km`;
}
