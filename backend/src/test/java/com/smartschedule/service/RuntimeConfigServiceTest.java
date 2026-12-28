package com.smartschedule.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.common.BusinessException;
import com.smartschedule.config.SmartScheduleProperties;
import com.smartschedule.entity.SysConfig;
import com.smartschedule.mapper.AccessLogMapper;
import com.smartschedule.mapper.ScheduleMapper;
import com.smartschedule.mapper.SysConfigMapper;
import com.smartschedule.mapper.TodoMapper;
import com.smartschedule.mapper.UserMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RuntimeConfigServiceTest {

  @Test
  void maskSecretAndSensitiveKeyDetection() {
    assertEquals("", RuntimeConfigService.maskSecret(null));
    assertEquals("", RuntimeConfigService.maskSecret("   "));
    assertEquals("****", RuntimeConfigService.maskSecret("12345678"));
    assertEquals("sk-a****6789", RuntimeConfigService.maskSecret("sk-abcdef123456789"));

    assertTrue(RuntimeConfigService.isSensitiveKey("ai.deepseek.api-key"));
    assertTrue(RuntimeConfigService.isSensitiveKey("ppocr_api_key"));
    assertTrue(RuntimeConfigService.isSensitiveKey("sms.access-key-secret"));
    assertTrue(RuntimeConfigService.isSensitiveKey("mineru-token"));
    assertFalse(RuntimeConfigService.isSensitiveKey("ai.deepseek.model"));
    assertFalse(RuntimeConfigService.isSensitiveKey("notice.content"));
    assertFalse(RuntimeConfigService.isSensitiveKey("push.quiet.default"));
  }

  @Test
  @SuppressWarnings("unchecked")
  void snapshotHidesAllSecretsForNonAdminAndMasksForAdmin() {
    SmartScheduleProperties props = new SmartScheduleProperties();
    props.getAi().getDeepseek().setApiKey("sk-deepseek-secret-9999");
    props.getPpocr().setApiKey("ppocr-secret-abcd");

    SysConfigMapper mapper = mock(SysConfigMapper.class);
    RuntimeConfigService service = new RuntimeConfigService(props, mapper);

    Map<String, Object> userSnap = service.snapshot(false);
    assertEquals(false, userSnap.get("isAdmin"));
    assertEquals(false, userSnap.get("canManageSecrets"));
    assertEquals(2, userSnap.get("hiddenSecretCount"));
    List<Map<String, Object>> userItems = (List<Map<String, Object>>) userSnap.get("items");
    assertTrue(userItems.stream().noneMatch(i -> Boolean.TRUE.equals(i.get("sensitive"))));
    assertFalse(userSnap.toString().contains("sk-deepseek-secret-9999"));
    assertFalse(userSnap.toString().contains("9999"));

    Map<String, Object> adminSnap = service.snapshot(true);
    assertEquals(true, adminSnap.get("isAdmin"));
    assertEquals(true, adminSnap.get("canManageSecrets"));
    assertEquals(2, adminSnap.get("hiddenSecretCount"));
    assertFalse(adminSnap.toString().contains("sk-deepseek-secret-9999"));
    assertTrue(adminSnap.toString().contains("sk-d****9999"));
    assertTrue(adminSnap.toString().contains("ppoc****abcd"));
    assertFalse(adminSnap.toString().contains("asr-api-key"));
    assertFalse(adminSnap.toString().contains("语音转写 ASR"));
  }

  @Test
  void listConfigsHidesSensitiveRowsForNonAdminAndMasksForAdmin() {
    SmartScheduleProperties props = new SmartScheduleProperties();
    SysConfigMapper mapper = mock(SysConfigMapper.class);
    SysConfig keyRow = new SysConfig();
    keyRow.setConfigKey("ai.deepseek.api-key");
    keyRow.setConfigValue("sk-live-secret-8888");
    SysConfig noticeRow = new SysConfig();
    noticeRow.setConfigKey("notice.content");
    noticeRow.setConfigValue("欢迎使用拾光集");

    when(mapper.selectList(any())).thenReturn(List.of(keyRow, noticeRow));

    RuntimeConfigService runtime = new RuntimeConfigService(props, mapper);
    AdminService adminService =
        new AdminService(
            mock(UserMapper.class),
            mock(TodoMapper.class),
            mock(ScheduleMapper.class),
            mock(AccessLogMapper.class),
            mapper,
            runtime);

    List<SysConfig> userRows = adminService.listConfigs(false);
    assertEquals(1, userRows.size());
    assertEquals("notice.content", userRows.get(0).getConfigKey());
    assertEquals("欢迎使用拾光集", userRows.get(0).getConfigValue());

    List<SysConfig> adminRows = adminService.listConfigs(true);
    assertEquals(2, adminRows.size());
    assertEquals("sk-l****8888", adminRows.get(0).getConfigValue());
    assertEquals("欢迎使用拾光集", adminRows.get(1).getConfigValue());
  }

  @Test
  void updateTargetAppliesLiveAndPersists() {
    SmartScheduleProperties props = new SmartScheduleProperties();
    SysConfigMapper mapper = mock(SysConfigMapper.class);
    when(mapper.selectOne(any())).thenReturn(null);

    RuntimeConfigService service = new RuntimeConfigService(props, mapper);
    Map<String, Object> saved = service.updateTarget("deepseek-api-key", "sk-new-key-12345");
    assertEquals("sk-n****2345", saved.get("maskedValue"));
    assertEquals("sk-new-key-12345", props.getAi().getDeepseek().getApiKey());
    verify(mapper).insert(any(SysConfig.class));

    service.updateTarget("ppocr-api-key", "ppocr-token-67890");
    assertEquals("ppocr-token-67890", props.getPpocr().getApiKey());

    assertThrows(BusinessException.class, () -> service.updateTarget("asr-api-key", "abc"));
    assertThrows(BusinessException.class, () -> service.updateTarget("deepseek-api-key", "   "));
    assertThrows(BusinessException.class, () -> service.updateTarget("unknown-target", "abc"));
  }
}
