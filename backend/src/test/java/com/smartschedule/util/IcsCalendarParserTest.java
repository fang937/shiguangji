package com.smartschedule.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.smartschedule.dto.ScheduleCreateRequest;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class IcsCalendarParserTest {

  @Test
  void parsesStandardMultiEventIcs() {
    String ics =
        "BEGIN:VCALENDAR\r\n"
            + "VERSION:2.0\r\n"
            + "BEGIN:VEVENT\r\n"
            + "SUMMARY:产品评审\\,第一期\r\n"
            + "LOCATION:三楼 302 会议室\r\n"
            + "DESCRIPTION:同步需求\r\n 确认排期\\n带笔记本\r\n"
            + "DTSTART;TZID=Asia/Shanghai:20261227T100000\r\n"
            + "DTEND;TZID=Asia/Shanghai:20261227T113000\r\n"
            + "END:VEVENT\r\n"
            + "BEGIN:VEVENT\r\n"
            + "SUMMARY:UTC线上例会\r\n"
            + "DTSTART:20261227T060000Z\r\n"
            + "DURATION:PT45M\r\n"
            + "END:VEVENT\r\n"
            + "BEGIN:VEVENT\r\n"
            + "SUMMARY:元旦放假\r\n"
            + "DTSTART;VALUE=DATE:20270101\r\n"
            + "DTEND;VALUE=DATE:20270102\r\n"
            + "END:VEVENT\r\n"
            + "END:VCALENDAR\r\n";

    List<ScheduleCreateRequest> list = IcsCalendarParser.parse(ics);
    assertEquals(3, list.size());

    assertEquals("产品评审,第一期", list.get(0).getTitle());
    assertEquals("三楼 302 会议室", list.get(0).getLocation());
    assertEquals("同步需求确认排期\n带笔记本", list.get(0).getRemark());
    assertEquals(LocalDateTime.of(2026, 12, 27, 10, 0), list.get(0).getStartTime());
    assertEquals(LocalDateTime.of(2026, 12, 27, 11, 30), list.get(0).getEndTime());
    assertEquals(4, list.get(0).getSource());

    // 06:00Z -> Asia/Shanghai 14:00 ~ 14:45
    assertEquals("UTC线上例会", list.get(1).getTitle());
    assertEquals(LocalDateTime.of(2026, 12, 27, 14, 0), list.get(1).getStartTime());
    assertEquals(LocalDateTime.of(2026, 12, 27, 14, 45), list.get(1).getEndTime());

    // 全天事件映射为 09:00 ~ 18:00
    assertEquals("元旦放假", list.get(2).getTitle());
    assertEquals(LocalDateTime.of(2027, 1, 1, 9, 0), list.get(2).getStartTime());
    assertEquals(LocalDateTime.of(2027, 1, 1, 18, 0), list.get(2).getEndTime());
  }
}
