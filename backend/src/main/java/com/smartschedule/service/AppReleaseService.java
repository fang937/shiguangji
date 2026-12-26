package com.smartschedule.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.PageResult;
import com.smartschedule.config.SmartScheduleProperties;
import com.smartschedule.dto.AppReleaseCreateRequest;
import com.smartschedule.entity.AppRelease;
import com.smartschedule.mapper.AppReleaseMapper;
import com.smartschedule.websocket.NotificationWebSocketHandler;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * APP 版本发布与自动更新服务：
 * - 支持上传 .wgt 增量热更新包与 .apk 整包（校验文件头 PK 魔数 + 自动计算 SHA-256）；
 * - 客户端启动或收到 WebSocket 广播时调用 checkUpdate 比对整数 versionCode；
 * - 支持一键下架回滚到上一个已发布版本。
 */
@Slf4j
@Service
public class AppReleaseService {

  private static final Pattern SAFE_FILENAME = Pattern.compile("^[A-Za-z0-9._-]+\\.(wgt|apk)$");
  private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

  private final AppReleaseMapper appReleaseMapper;
  private final SmartScheduleProperties properties;
  private final NotificationWebSocketHandler webSocketHandler;

  public AppReleaseService(
      AppReleaseMapper appReleaseMapper,
      SmartScheduleProperties properties,
      NotificationWebSocketHandler webSocketHandler) {
    this.appReleaseMapper = appReleaseMapper;
    this.properties = properties;
    this.webSocketHandler = webSocketHandler;
  }

  /** 上传 .wgt 或 .apk 安装包到本地持久目录，返回下载地址与 SHA-256 */
  public Map<String, Object> uploadPackage(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessException("请先选择要上传的 .wgt 或 .apk 安装包");
    }
    String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().trim();
    String lower = original.toLowerCase(Locale.ROOT);
    String pkgType;
    if (lower.endsWith(".wgt")) {
      pkgType = "wgt";
    } else if (lower.endsWith(".apk")) {
      pkgType = "apk";
    } else {
      throw new BusinessException("仅支持上传 .wgt（热更新包）或 .apk（Android 整包）文件");
    }

    Path storageDir = resolveStorageDir();
    String safeName =
        "shiguangji-"
            + LocalDateTime.now().format(TS_FMT)
            + "-"
            + UUID.randomUUID().toString().substring(0, 8)
            + "."
            + pkgType;
    Path target = storageDir.resolve(safeName).normalize();
    if (!target.startsWith(storageDir)) {
      throw new BusinessException("非法文件路径");
    }

    String sha256;
    long size;
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      try (InputStream rawIn = file.getInputStream();
          DigestInputStream dis = new DigestInputStream(rawIn, digest)) {
        Files.copy(dis, target, StandardCopyOption.REPLACE_EXISTING);
      }
      size = Files.size(target);
      // 校验 ZIP/APK/WGT 文件头（PK\x03\x04）
      if (size < 4 || !hasZipMagic(target)) {
        Files.deleteIfExists(target);
        throw new BusinessException("上传的文件不是有效的 .wgt/.apk 压缩包");
      }
      sha256 = toHex(digest.digest());
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      try {
        Files.deleteIfExists(target);
      } catch (IOException ignored) {
        // ignore
      }
      throw new BusinessException("保存安装包失败：" + e.getMessage());
    }

    Map<String, Object> data = new LinkedHashMap<>();
    data.put("fileName", safeName);
    data.put("pkgType", pkgType);
    data.put("fileSize", size);
    data.put("sha256", sha256);
    data.put("downloadUrl", "/api/app/release/download/" + safeName);
    log.info("管理员上传新安装包 file={}, type={}, size={}, sha256={}", safeName, pkgType, size, sha256);
    return data;
  }

  /** 发布新版本并按需向在线客户端推送更新提醒 */
  public AppRelease publish(Long publisherId, AppReleaseCreateRequest req) {
    String platform = normalizePlatform(req.getPlatform());
    String pkgType = req.getPkgType().trim().toLowerCase(Locale.ROOT);
    if (!"wgt".equals(pkgType) && !"apk".equals(pkgType)) {
      throw new BusinessException("包类型仅支持 wgt 或 apk");
    }
    String url = req.getDownloadUrl().trim();
    if (!url.startsWith("/api/app/release/download/")
        && !url.startsWith("https://")
        && !url.startsWith("http://")) {
      throw new BusinessException("下载地址必须为已上传包路径或有效的 http/https 链接");
    }

    long dupCount =
        appReleaseMapper.selectCount(
            Wrappers.<AppRelease>lambdaQuery()
                .eq(AppRelease::getPlatform, platform)
                .eq(AppRelease::getVersionCode, req.getVersionCode()));
    if (dupCount > 0) {
      throw new BusinessException("该平台已存在版本码 " + req.getVersionCode() + "，请递增版本码后发布");
    }

    int minSupported =
        req.getMinSupportedVersionCode() == null
            ? 0
            : Math.max(0, req.getMinSupportedVersionCode());
    if (minSupported > req.getVersionCode()) {
      throw new BusinessException("最低兼容版本码不能大于当前发布版本码");
    }

    AppRelease release = new AppRelease();
    release.setPlatform(platform);
    release.setVersionName(req.getVersionName().trim());
    release.setVersionCode(req.getVersionCode());
    release.setPkgType(pkgType);
    release.setDownloadUrl(url);
    release.setFileSize(req.getFileSize() == null ? 0L : Math.max(0L, req.getFileSize()));
    release.setSha256(StringUtils.hasText(req.getSha256()) ? req.getSha256().trim() : "");
    release.setReleaseNotes(
        StringUtils.hasText(req.getReleaseNotes())
            ? req.getReleaseNotes().trim()
            : "优化交互体验与性能稳定性");
    release.setForceUpdate(Objects.equals(req.getForceUpdate(), 1) ? 1 : 0);
    release.setMinSupportedVersionCode(minSupported);
    release.setStatus(1);
    release.setPublisherId(publisherId);
    appReleaseMapper.insert(release);

    if (!Boolean.FALSE.equals(req.getNotifyOnline())) {
      broadcastRelease(release);
    }
    log.info(
        "发布新版本 id={}, platform={}, v{} ({}), type={}",
        release.getId(),
        platform,
        release.getVersionName(),
        release.getVersionCode(),
        pkgType);
    return release;
  }

  /** 客户端检查更新（免登录可调，保证旧版本未登录也能自动升级） */
  public Map<String, Object> checkUpdate(String platform, int currentVersionCode) {
    String plat = normalizePlatform(platform);
    AppRelease latest =
        appReleaseMapper.selectOne(
            Wrappers.<AppRelease>lambdaQuery()
                .eq(AppRelease::getPlatform, plat)
                .eq(AppRelease::getStatus, 1)
                .orderByDesc(AppRelease::getVersionCode)
                .orderByDesc(AppRelease::getId)
                .last("LIMIT 1"));

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("platform", plat);
    res.put("currentVersionCode", currentVersionCode);
    if (latest == null || latest.getVersionCode() == null || latest.getVersionCode() <= currentVersionCode) {
      res.put("hasUpdate", false);
      res.put("latest", latest == null ? null : toReleasePayload(latest, currentVersionCode));
      return res;
    }

    res.put("hasUpdate", true);
    res.put("latest", toReleasePayload(latest, currentVersionCode));
    return res;
  }

  /** 管理后台分页查询发布历史 */
  public PageResult<AppRelease> page(String platform, long current, long size) {
    LambdaQueryWrapper<AppRelease> wrapper =
        Wrappers.<AppRelease>lambdaQuery()
            .eq(StringUtils.hasText(platform), AppRelease::getPlatform, normalizePlatform(platform))
            .orderByDesc(AppRelease::getVersionCode)
            .orderByDesc(AppRelease::getId);
    return PageResult.of(
        appReleaseMapper.selectPage(new Page<>(current, Math.min(size, 50)), wrapper));
  }

  /** 上架 / 下架（下架当前最新版即自动回滚到上一个生效版本） */
  public AppRelease updateStatus(Long id, Integer status) {
    AppRelease release = appReleaseMapper.selectById(id);
    if (release == null) {
      throw new BusinessException("版本记录不存在");
    }
    int next = Objects.equals(status, 1) ? 1 : 0;
    release.setStatus(next);
    appReleaseMapper.updateById(release);
    if (next == 1) {
      broadcastRelease(release);
    }
    return release;
  }

  /** 删除版本记录（允许删除已下架记录，并清理对应本地包文件） */
  public void delete(Long id) {
    AppRelease release = appReleaseMapper.selectById(id);
    if (release == null) {
      throw new BusinessException("版本记录不存在");
    }
    if (Objects.equals(release.getStatus(), 1)) {
      throw new BusinessException("请先下架该版本后再删除");
    }
    appReleaseMapper.deleteById(id);
    cleanupLocalFileIfUnused(release.getDownloadUrl());
  }

  /** 校验并读取可供客户端下载的安装包文件资源 */
  public Resource loadDownloadResource(String fileName) {
    if (!StringUtils.hasText(fileName) || !SAFE_FILENAME.matcher(fileName).matches()) {
      throw new BusinessException("非法的安装包文件名");
    }
    Path storageDir = resolveStorageDir();
    Path target = storageDir.resolve(fileName).normalize();
    if (!target.startsWith(storageDir) || !Files.exists(target) || !Files.isRegularFile(target)) {
      throw new BusinessException("安装包文件不存在");
    }
    return new FileSystemResource(target);
  }

  private void broadcastRelease(AppRelease release) {
    Map<String, Object> data = toReleasePayload(release, 0);
    Map<String, Object> msg = new LinkedHashMap<>();
    msg.put("type", "app_update");
    msg.put("title", "发现新版本 v" + release.getVersionName());
    msg.put("content", release.getReleaseNotes());
    msg.put("data", data);
    msg.put("time", LocalDateTime.now().toString());
    int delivered = webSocketHandler.broadcast(msg);
    log.info("广播新版本更新通知 v{}, 推送在线会话数={}", release.getVersionName(), delivered);
  }

  private Map<String, Object> toReleasePayload(AppRelease release, int currentVersionCode) {
    boolean force =
        Objects.equals(release.getForceUpdate(), 1)
            || (release.getMinSupportedVersionCode() != null
                && release.getMinSupportedVersionCode() > 0
                && currentVersionCode > 0
                && currentVersionCode < release.getMinSupportedVersionCode());
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("id", release.getId());
    map.put("platform", release.getPlatform());
    map.put("versionName", release.getVersionName());
    map.put("versionCode", release.getVersionCode());
    map.put("pkgType", release.getPkgType());
    map.put("downloadUrl", release.getDownloadUrl());
    map.put("fileSize", release.getFileSize());
    map.put("sha256", release.getSha256());
    map.put("releaseNotes", release.getReleaseNotes());
    map.put("forceUpdate", force);
    map.put("minSupportedVersionCode", release.getMinSupportedVersionCode());
    map.put("publishTime", release.getCreateTime());
    return map;
  }

  private void cleanupLocalFileIfUnused(String downloadUrl) {
    if (!StringUtils.hasText(downloadUrl)
        || !downloadUrl.startsWith("/api/app/release/download/")) {
      return;
    }
    long refCount =
        appReleaseMapper.selectCount(
            Wrappers.<AppRelease>lambdaQuery().eq(AppRelease::getDownloadUrl, downloadUrl));
    if (refCount > 0) {
      return;
    }
    String fileName = downloadUrl.substring("/api/app/release/download/".length());
    if (!SAFE_FILENAME.matcher(fileName).matches()) {
      return;
    }
    try {
      Path storageDir = resolveStorageDir();
      Path target = storageDir.resolve(fileName).normalize();
      if (target.startsWith(storageDir)) {
        Files.deleteIfExists(target);
      }
    } catch (IOException ignored) {
      // ignore
    }
  }

  private Path resolveStorageDir() {
    Path dir = Paths.get(properties.getRelease().getStorageDir()).toAbsolutePath().normalize();
    try {
      Files.createDirectories(dir);
    } catch (IOException e) {
      throw new BusinessException("无法初始化安装包存储目录：" + e.getMessage());
    }
    return dir;
  }

  private static String normalizePlatform(String platform) {
    if (!StringUtils.hasText(platform)) {
      return "android";
    }
    String p = platform.trim().toLowerCase(Locale.ROOT);
    return "ios".equals(p) ? "ios" : "android";
  }

  private static boolean hasZipMagic(Path file) throws IOException {
    byte[] head = new byte[4];
    try (InputStream in = Files.newInputStream(file)) {
      int read = in.read(head);
      return read == 4 && head[0] == 0x50 && head[1] == 0x4B;
    }
  }

  private static String toHex(byte[] bytes) {
    StringBuilder sb = new StringBuilder(bytes.length * 2);
    for (byte b : bytes) {
      sb.append(String.format("%02x", b));
    }
    return sb.toString();
  }
}
