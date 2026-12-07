package com.smartschedule.algo;

import com.smartschedule.config.SmartScheduleProperties;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

/** 高德地图 Web-API：通勤时间预估（未配置 Key 时退化为直线距离估算） */
@Slf4j
@Service
public class AmapClient {

  private static final String DRIVING_URL =
      "https://restapi.amap.com/v3/direction/driving?origin={origin}&destination={destination}&key={key}";
  private static final String GEO_URL =
      "https://restapi.amap.com/v3/geocode/geo?address={address}&city={city}&key={key}";
  private static final String REGEO_URL =
      "https://restapi.amap.com/v3/geocode/regeo?location={location}&key={key}";
  private static final int DEFAULT_COMMUTE_MINUTES = 20;
  private static final double AVERAGE_SPEED_KM_PER_HOUR = 20.0;

  private final RestTemplate restTemplate;
  private final SmartScheduleProperties properties;

  public AmapClient(RestTemplate restTemplate, SmartScheduleProperties properties) {
    this.restTemplate = restTemplate;
    this.properties = properties;
  }

  public int estimateCommuteMinutes(
      BigDecimal fromLng, BigDecimal fromLat, BigDecimal toLng, BigDecimal toLat) {
    if (fromLng == null || fromLat == null || toLng == null || toLat == null) {
      return DEFAULT_COMMUTE_MINUTES;
    }
    if (!StringUtils.hasText(properties.getMap().getAmap().getKey())) {
      return estimateByDistance(
          fromLng.doubleValue(), fromLat.doubleValue(), toLng.doubleValue(), toLat.doubleValue());
    }
    try {
      String origin = fromLng.toPlainString() + "," + fromLat.toPlainString();
      String destination = toLng.toPlainString() + "," + toLat.toPlainString();
      Map<?, ?> response =
          restTemplate.getForObject(
              DRIVING_URL, Map.class, origin, destination, properties.getMap().getAmap().getKey());
      return extractDriveMinutes(response);
    } catch (Exception e) {
      log.warn("高德通勤计算失败，退化为距离估算: {}", e.getMessage());
      return estimateByDistance(
          fromLng.doubleValue(), fromLat.doubleValue(), toLng.doubleValue(), toLat.doubleValue());
    }
  }

  @SuppressWarnings("unchecked")
  private int extractDriveMinutes(Map<?, ?> response) {
    if (response == null || !"1".equals(String.valueOf(response.get("status")))) {
      return DEFAULT_COMMUTE_MINUTES;
    }
    Map<String, Object> route = (Map<String, Object>) response.get("route");
    if (route == null) {
      return DEFAULT_COMMUTE_MINUTES;
    }
    List<Map<String, Object>> paths = (List<Map<String, Object>>) route.get("paths");
    if (paths == null || paths.isEmpty()) {
      return DEFAULT_COMMUTE_MINUTES;
    }
    Object duration = paths.get(0).get("duration");
    if (duration == null) {
      return DEFAULT_COMMUTE_MINUTES;
    }
    int seconds = Integer.parseInt(String.valueOf(duration));
    return Math.max(1, (int) Math.ceil(seconds / 60.0));
  }

  /** 地址解析为经纬度（未配置 Key 返回 null，由客户端降级处理） */
  @SuppressWarnings("unchecked")
  public Map<String, Object> geocode(String address, String city) {
    if (!StringUtils.hasText(properties.getMap().getAmap().getKey())
        || !StringUtils.hasText(address)) {
      return null;
    }
    try {
      Map<?, ?> response =
          restTemplate.getForObject(
              GEO_URL,
              Map.class,
              address,
              city == null ? "" : city,
              properties.getMap().getAmap().getKey());
      if (response == null || !"1".equals(String.valueOf(response.get("status")))) {
        return null;
      }
      List<Map<String, Object>> geocodes = (List<Map<String, Object>>) response.get("geocodes");
      if (geocodes == null || geocodes.isEmpty()) {
        return null;
      }
      Map<String, Object> first = geocodes.get(0);
      Object location = first.get("location");
      if (location == null) {
        return null;
      }
      String[] parts = String.valueOf(location).split(",");
      if (parts.length != 2) {
        return null;
      }
      Map<String, Object> result = new java.util.LinkedHashMap<>();
      result.put("longitude", new BigDecimal(parts[0]));
      result.put("latitude", new BigDecimal(parts[1]));
      result.put("formattedAddress", first.get("formatted_address"));
      result.put("level", first.get("level"));
      return result;
    } catch (Exception e) {
      log.warn("高德地理编码失败: {}", e.getMessage());
      return null;
    }
  }

  /** 逆地理编码：经纬度转地址（未配置 Key 返回 null） */
  @SuppressWarnings("unchecked")
  public String reverseGeocode(BigDecimal lng, BigDecimal lat) {
    if (!StringUtils.hasText(properties.getMap().getAmap().getKey())
        || lng == null
        || lat == null) {
      return null;
    }
    try {
      String location = lng.toPlainString() + "," + lat.toPlainString();
      Map<?, ?> response =
          restTemplate.getForObject(
              REGEO_URL, Map.class, location, properties.getMap().getAmap().getKey());
      if (response == null || !"1".equals(String.valueOf(response.get("status")))) {
        return null;
      }
      Map<String, Object> regeocode = (Map<String, Object>) response.get("regeocode");
      return regeocode == null ? null : (String) regeocode.get("formatted_address");
    } catch (Exception e) {
      log.warn("高德逆地理编码失败: {}", e.getMessage());
      return null;
    }
  }

  private int estimateByDistance(double fromLng, double fromLat, double toLng, double toLat) {
    double km = haversineKm(fromLat, fromLng, toLat, toLng);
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
