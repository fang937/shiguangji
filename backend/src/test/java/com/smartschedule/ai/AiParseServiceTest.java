package com.smartschedule.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.common.BusinessException;
import com.smartschedule.config.SmartScheduleProperties;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.client.RestTemplate;

class AiParseServiceTest {

  private final AiParseService service =
      new AiParseService(new RestTemplate(), new ObjectMapper(), new SmartScheduleProperties());

  @Test
  void parseBatchSplitsMultiScheduleAndInheritsDateAndExtractsRange() {
    String text = "明天上午9点到11点在行政楼开会，下午3点图书馆讨论大创，后天晚上7点体育馆打球";
    List<ParsedTodo> items = service.parseBatch(text);

    assertEquals(3, items.size(), "应该拆分为 3 条日程");

    LocalDate tomorrow = LocalDate.now().plusDays(1);
    LocalDate dayAfterTomorrow = LocalDate.now().plusDays(2);

    ParsedTodo first = items.get(0);
    assertEquals(LocalDateTime.of(tomorrow, java.time.LocalTime.of(9, 0)), first.getStartTime());
    assertEquals(LocalDateTime.of(tomorrow, java.time.LocalTime.of(11, 0)), first.getEndTime());
    assertNotNull(first.getLocation());
    assertTrue(first.getLocation().contains("行政楼"));

    ParsedTodo second = items.get(1);
    assertEquals(tomorrow, second.getStartTime().toLocalDate(), "第二条未指定日期应继承第一条的明天");
    assertEquals(15, second.getStartTime().getHour());
    assertNotNull(second.getLocation());
    assertTrue(second.getLocation().contains("图书馆"));

    ParsedTodo third = items.get(2);
    assertEquals(dayAfterTomorrow, third.getStartTime().toLocalDate());
    assertEquals(19, third.getStartTime().getHour());
    assertNotNull(third.getLocation());
    assertTrue(third.getLocation().contains("体育馆"));
  }

  @Test
  void parseSingleScheduleExtractsTimeRangeCleanly() {
    String text = "明天下午2点半至4点在图书馆三楼讨论大创项目";
    ParsedTodo item = service.parse(text);

    LocalDate tomorrow = LocalDate.now().plusDays(1);
    assertEquals(LocalDateTime.of(tomorrow, java.time.LocalTime.of(14, 30)), item.getStartTime());
    assertEquals(LocalDateTime.of(tomorrow, java.time.LocalTime.of(16, 0)), item.getEndTime());
    assertNotNull(item.getLocation());
    assertTrue(item.getLocation().contains("图书馆三楼"));
  }

  @Test
  void parseSingleTextViaBatchReturnsOneItem() {
    List<ParsedTodo> items = service.parseBatch("今天下午三点去菜鸟驿站取快递");
    assertEquals(1, items.size());
    assertEquals(LocalDate.now(), items.get(0).getStartTime().toLocalDate());
    assertEquals(15, items.get(0).getStartTime().getHour());
  }

  @Test
  void transcribeAudioRejectsEmptyFileAndMissingKey() {
    MockMultipartFile empty = new MockMultipartFile("file", "voice.wav", "audio/wav", new byte[0]);
    BusinessException emptyEx =
        assertThrows(BusinessException.class, () -> service.transcribeAudio(empty));
    assertTrue(emptyEx.getMessage().contains("不能为空"));

    MockMultipartFile sample =
        new MockMultipartFile(
            "file", "voice.wav", "audio/wav", "RIFF".getBytes(StandardCharsets.UTF_8));
    BusinessException keyEx =
        assertThrows(BusinessException.class, () -> service.transcribeAudio(sample));
    assertTrue(keyEx.getMessage().contains("密钥"));
  }
}
