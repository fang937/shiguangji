import { http } from '@/utils/request';

export const mapApi = {
  /** 地址解析为经纬度（未配置 AMAP_KEY 时返回 null） */
  geocode: (address, city) => http.get('/map/geocode', { address, city }),
  /** 经纬度转地址 */
  regeo: (lng, lat) => http.get('/map/regeo', { lng, lat })
};
