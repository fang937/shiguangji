package com.smartschedule.algo;

import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** 通勤时长估算：纯本地计算，按经纬度直线距离与平均时速折算，不依赖第三方地图服务 */
@Component
public class CommuteEstimator {

  private static final int DEFAULT_COMMUTE_MINUTES = 20;
  private static final double AVERAGE_SPEED_KM_PER_HOUR = 20.0;

  /** 通勤时长预估（分钟）；缺少坐标时返回默认 20 分钟 */
  public int estimateCommuteMinutes(
      BigDecimal fromLng, BigDecimal fromLat, BigDecimal toLng, BigDecimal toLat) {
    if (fromLng == null || fromLat == null || toLng == null || toLat == null) {
      return DEFAULT_COMMUTE_MINUTES;
    }
    double km =
        haversineKm(
            fromLat.doubleValue(),
            fromLng.doubleValue(),
            toLat.doubleValue(),
            toLng.doubleValue());
    return Math.max(5, (int) Math.ceil(km / AVERAGE_SPEED_KM_PER_HOUR * 60) + 10);
  }

  private double haversineKm(double lat1, double lng1, double lat2, double lng2) {
    double earthRadius = 6371.0;
    double dLat = Math.toRadians(lat2 - lat1);
    double dLng = Math.toRadians(lng2 - lng1);
    double a =
        Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2)
                * Math.sin(dLng / 2);
    return earthRadius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  }
}
