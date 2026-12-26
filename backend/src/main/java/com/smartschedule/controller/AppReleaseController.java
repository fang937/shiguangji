package com.smartschedule.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.PageResult;
import com.smartschedule.common.Result;
import com.smartschedule.dto.AppReleaseCreateRequest;
import com.smartschedule.entity.AppRelease;
import com.smartschedule.service.AppReleaseService;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** APP 自动更新检查/下载接口（公开） + Web 后台发版管理接口（仅管理员） */
@RestController
public class AppReleaseController {

  private final AppReleaseService appReleaseService;

  public AppReleaseController(AppReleaseService appReleaseService) {
    this.appReleaseService = appReleaseService;
  }

  /** 客户端自动检查更新（免登录，支持冷启动即检查） */
  @GetMapping("/api/app/version/check")
  public Result<Map<String, Object>> checkUpdate(
      @RequestParam(defaultValue = "android") String platform,
      @RequestParam(defaultValue = "0") int versionCode) {
    return Result.ok(appReleaseService.checkUpdate(platform, versionCode));
  }

  /** 下载已上传的 .wgt / .apk 更新包（免登录） */
  @GetMapping("/api/app/release/download/{fileName:.+}")
  public ResponseEntity<Resource> download(@PathVariable String fileName) {
    Resource resource = appReleaseService.loadDownloadResource(fileName);
    String contentType =
        fileName.toLowerCase().endsWith(".apk")
            ? "application/vnd.android.package-archive"
            : MediaType.APPLICATION_OCTET_STREAM_VALUE;
    String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(contentType))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + encoded + "\"")
        .body(resource);
  }

  /** 管理员上传 .wgt / .apk 安装包 */
  @SaCheckRole("admin")
  @PostMapping(value = "/api/admin/releases/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Result<Map<String, Object>> upload(@RequestParam("file") MultipartFile file) {
    return Result.ok(appReleaseService.uploadPackage(file));
  }

  /** 管理员发布新版本 */
  @SaCheckRole("admin")
  @PostMapping("/api/admin/releases")
  public Result<AppRelease> publish(@Valid @RequestBody AppReleaseCreateRequest request) {
    return Result.ok(appReleaseService.publish(StpUtil.getLoginIdAsLong(), request));
  }

  /** 管理员查询历史版本列表 */
  @SaCheckRole("admin")
  @GetMapping("/api/admin/releases")
  public Result<PageResult<AppRelease>> list(
      @RequestParam(required = false) String platform,
      @RequestParam(defaultValue = "1") long current,
      @RequestParam(defaultValue = "10") long size) {
    return Result.ok(appReleaseService.page(platform, current, size));
  }

  /** 管理员上架 / 下架回滚版本 */
  @SaCheckRole("admin")
  @PutMapping("/api/admin/releases/{id}/status")
  public Result<AppRelease> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
    return Result.ok(appReleaseService.updateStatus(id, status));
  }

  /** 管理员删除已下架版本 */
  @SaCheckRole("admin")
  @DeleteMapping("/api/admin/releases/{id}")
  public Result<Void> delete(@PathVariable Long id) {
    appReleaseService.delete(id);
    return Result.ok();
  }
}
