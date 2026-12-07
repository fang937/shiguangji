package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 系统配置（运营配置） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_config")
public class SysConfig extends BaseEntity {

  private String configKey;
  private String configValue;
  private String remark;
}
