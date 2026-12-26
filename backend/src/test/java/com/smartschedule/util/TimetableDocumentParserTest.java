package com.smartschedule.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.service.PpOcrClient.OcrDocumentResult;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TimetableDocumentParserTest {

  @Test
  void parsesUniversityHtmlTableWithRowspanAndMultiCourseCell() {
    String html =
        """
        <table>
          <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th><th>星期五</th></tr>
          <tr>
            <td>1-2节</td>
            <td rowspan="1">高等数学(上)<br/>1-16周 教一-302<br/>张教授</td>
            <td></td>
            <td>操作系统<br/>1-8周 实验楼405 李老师<br/><br/>计算机网络<br/>9-16周 逸夫楼201 王老师</td>
            <td></td>
            <td>大学英语<br/>1-16(双)周 博学楼A204</td>
          </tr>
          <tr>
            <td>3-4节</td>
            <td></td>
            <td>数据结构<br/>1-16(单)周 教二-101</td>
            <td></td>
            <td></td>
            <td></td>
          </tr>
        </table>
        """;

    List<Map<String, Object>> courses = TimetableDocumentParser.parseHtmlTable(html);
    assertEquals(5, courses.size(), "应解析出 5 门课程: " + courses);

    Map<String, Object> math =
        courses.stream().filter(c -> String.valueOf(c.get("courseName")).contains("高等数学")).findFirst().orElseThrow();
    assertEquals(1, math.get("dayOfWeek"));
    assertEquals(1, math.get("startPeriod"));
    assertEquals(2, math.get("endPeriod"));
    assertEquals("教一-302", math.get("location"));
    assertEquals("张教授", math.get("teacher"));

    Map<String, Object> eng =
        courses.stream().filter(c -> String.valueOf(c.get("courseName")).contains("大学英语")).findFirst().orElseThrow();
    assertEquals(5, eng.get("dayOfWeek"));
    assertEquals(2, eng.get("weekParity"));

    Map<String, Object> ds =
        courses.stream().filter(c -> String.valueOf(c.get("courseName")).contains("数据结构")).findFirst().orElseThrow();
    assertEquals(2, ds.get("dayOfWeek"));
    assertEquals(3, ds.get("startPeriod"));
    assertEquals(1, ds.get("weekParity"));
  }

  @Test
  void detectsOverlappingConflictsButAllowsOddEvenCoexistence() {
    Map<String, Object> a =
        Map.of(
            "courseName", "高等数学", "dayOfWeek", 1, "startPeriod", 1, "endPeriod", 2,
            "startWeek", 1, "endWeek", 16, "weekParity", 1);
    Map<String, Object> b =
        Map.of(
            "courseName", "物理实验", "dayOfWeek", 1, "startPeriod", 1, "endPeriod", 2,
            "startWeek", 1, "endWeek", 16, "weekParity", 2);
    assertTrue(
        TimetableDocumentParser.detectConflicts(
                List.of(new java.util.HashMap<>(a), new java.util.HashMap<>(b)))
            .isEmpty(),
        "单双周课程不应判定冲突");

    Map<String, Object> c =
        Map.of(
            "courseName", "大学体育", "dayOfWeek", 1, "startPeriod", 2, "endPeriod", 3,
            "startWeek", 1, "endWeek", 8, "weekParity", 0);
    List<String> conflicts =
        TimetableDocumentParser.detectConflicts(
            List.of(new java.util.HashMap<>(a), new java.util.HashMap<>(c)));
    assertFalse(conflicts.isEmpty(), "同周重叠节次应判定冲突");
  }

  @Test
  void fallsBackToPlainTextAndCapturesHomework() {
    OcrDocumentResult ocr =
        new OcrDocumentResult(
            "PP-StructureV3",
            "Mon 1-2 08:00-09:40 Calculus Room A302 [1-16]\nWed 3-4 10:00-11:40 OS Lab 405 [1-16]\nFri 5-6 14:00-15:40 Physics B201\n《操作系统》实验报告 截止时间：2026-12-28 23:59 未交",
            List.of(),
            "Mon 1-2 08:00-09:40 Calculus Room A302 [1-16]\nWed 3-4 10:00-11:40 OS Lab 405 [1-16]\nFri 5-6 14:00-15:40 Physics B201\n《操作系统》实验报告 截止时间：2026-12-28 23:59 未交");
    Map<String, Object> res =
        TimetableDocumentParser.parse(ocr, LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 21), 2);
    assertEquals(3, ((Number) res.get("courseCount")).intValue(), "应解析出 Mon/Wed/Fri 三门课: " + res.get("courses"));
    assertTrue(((Number) res.get("itemCount")).intValue() >= 1);
  }
}
