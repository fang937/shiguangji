package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.algo.AmapClient;
import com.smartschedule.common.Result;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 地图能力：地址解析 / 逆地理编码（高德 Web-API） 未配置 AMAP_KEY 时返回 data=null，客户端应允许手动填写经纬度。 */
@RestController
@RequestMapping("/api/map")
public class MapController {

  private final AmapClient amapClient;

  public MapController(AmapClient amapClient) {
    this.amapClient = amapClient;
  }

  @GetMapping("/geocode")
  public Result<Map<String, Object>> geocode(
      @RequestParam String address, @RequestParam(required = false) String city) {
    StpUtil.checkLogin();
    return Result.ok(amapClient.geocode(address, city));
  }

  @GetMapping("/regeo")
  public Result<String> reverseGeocode(@RequestParam BigDecimal lng, @RequestParam BigDecimal lat) {
    StpUtil.checkLogin();
    return Result.ok(amapClient.reverseGeocode(lng, lat));
  }
}
