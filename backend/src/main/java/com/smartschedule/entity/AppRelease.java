package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** APP 版本发布与自动更新记录（支持 .wgt 增量热更新与 .apk 整包更新） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("app_release")
public class AppRelease extends BaseEntity {

  /** 平台：android / ios */
  private String platform;

  /** 展示版本号，例如 1.1.1 */
  private String versionName;

  /** 递增整数版本码，例如 111 */
  private Integer versionCode;

  /** 包类型：wgt（增量热更新）/ apk（整包安装） */
  private String pkgType;

  /** 下载地址（相对路径 /api/app/release/download/xxx 或完整 https URL） */
  private String downloadUrl;

  /** 文件字节数 */
  private Long fileSize;

  /** 安装包 SHA-256 校验值 */
  private String sha256;

  /** 本次更新内容说明 */
  private String releaseNotes;

  /** 1强制更新 0可选更新 */
  private Integer forceUpdate;

  /** 低于该版本码的客户端自动升级为强制更新 */
  private Integer minSupportedVersionCode;

  /** 1已发布生效 0已下架/回滚 */
  private Integer status;

  /** 发布人管理员 ID */
  private Long publisherId;
}
