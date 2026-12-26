package com.smartschedule.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.config.SmartScheduleProperties;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

class UniPushClientTest {

  @Test
  @SuppressWarnings("unchecked")
  void buildPushBodyContainsAllMajorAndroidVendors() throws Exception {
    SmartScheduleProperties props = new SmartScheduleProperties();
    SmartScheduleProperties.UniPush cfg = props.getPush().getUnipush();
    cfg.setPackageName("com.smartschedule.app");
    cfg.setChannelId("smartschedule_important");
    cfg.setChannelName("行程提醒与好友分享");

    UniPushClient client = new UniPushClient(new RestTemplate(), props, null, new ObjectMapper());
    Map<String, Object> body =
        client.buildPushBody(
            "cid_test_001",
            "行程提醒",
            "15分钟后：项目评审",
            Map.of("type", "reminder", "messageId", 42),
            cfg);

    assertNotNull(body.get("request_id"));
    Map<String, Object> settings = (Map<String, Object>) body.get("settings");
    assertEquals(86400000L, settings.get("ttl"));

    Map<String, Object> pushChannel = (Map<String, Object>) body.get("push_channel");
    Map<String, Object> android = (Map<String, Object>) pushChannel.get("android");
    Map<String, Object> ups = (Map<String, Object>) android.get("ups");
    Map<String, Object> notification = (Map<String, Object>) ups.get("notification");
    assertEquals("intent", notification.get("click_type"));
    assertTrue(String.valueOf(notification.get("intent")).contains("com.smartschedule.app"));

    Map<String, Object> options = (Map<String, Object>) ups.get("options");
    assertNotNull(options.get("HW"));
    assertNotNull(options.get("HO"));
    assertNotNull(options.get("XM"));
    assertNotNull(options.get("OP"));
    assertNotNull(options.get("VV"));
    assertNotNull(options.get("MZ"));
    assertNotNull(options.get("ALL"));
    assertNotNull(pushChannel.get("ios"));
  }
}
