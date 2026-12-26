package com.smartschedule.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CampusScheduleParserTest {

  @Test
  void parsesChaoxingHomeworkExamAndWeeklyCourses() {
    String sample =
        "《数据结构与算法》 第5次实验报告 截止时间：2026-12-28 23:59 未交\n"
            + "高等数学 期末考试 2026-12-30 09:00-11:00 地点：博学楼A204\n"
            + "周一 第1-2节 08:00-09:40 操作系统 教一-302 张教授 [1-16周]\n"
            + "周三 第3-4节 计算机网络 实验楼405 李老师\n";

    LocalDate today = LocalDate.of(2026, 12, 26); // Saturday
    List<Map<String, Object>> parsed =
        CampusScheduleParser.parse(sample, today, LocalDate.of(2026, 12, 21), 2);

    assertTrue(parsed.size() >= 4, "应解析出作业、考试和下周课程: " + parsed.size());
    assertEquals("homework", parsed.get(0).get("kind"));
    assertEquals("both", parsed.get(0).get("importAs"));
    assertEquals("exam", parsed.get(1).get("kind"));
    assertEquals("博学楼A204", parsed.get(1).get("location"));
    assertEquals(1, parsed.get(1).get("hardConstraint"));
    assertEquals(30, parsed.get(1).get("remindOffsetMinutes"));
    assertTrue(parsed.stream().anyMatch(x -> "course".equals(x.get("kind")) && String.valueOf(x.get("title")).contains("操作系统")));
    assertTrue(parsed.stream().anyMatch(x -> "course".equals(x.get("kind")) && String.valueOf(x.get("title")).contains("计算机网络")));

    // 周六选择展开 1 周时，仍应正确展开下周一的课程而非空结果
    List<Map<String, Object>> oneWeek =
        CampusScheduleParser.parse("周一 第1-2节 08:00-09:40 操作系统 教一-302 [1-16周]", today, LocalDate.of(2026, 12, 21), 1);
    assertEquals(1, oneWeek.size());
    assertTrue(String.valueOf(oneWeek.get(0).get("startTime")).startsWith("2026-12-28"));
  }
}
