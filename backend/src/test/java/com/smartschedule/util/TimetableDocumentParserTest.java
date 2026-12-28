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

  @Test
  void parsesMultiRowTitleHeaderChinesePeriodsAndMarkdownPipeTable() {
    String htmlWithMultiTitle =
        """
        <table>
          <tr><td colspan="6">2026-2027学年第一学期学生课表</td></tr>
          <tr><td colspan="6">学院：计算机学院</td></tr>
          <tr><td colspan="6">班级：计科2401</td></tr>
          <tr><td colspan="6">姓名：张三</td></tr>
          <tr><td colspan="6">打印时间：2026-12-28</td></tr>
          <tr><th>节次</th><th>一</th><th>二</th><th>三</th><th>四</th><th>五</th></tr>
          <tr><td>一二节</td><td>编译原理<br/>1-16周 教三-201</td><td></td><td></td><td></td><td></td></tr>
          <tr><td>3、4节</td><td></td><td>软件工程<br/>1-16周 实验楼302</td><td></td><td></td><td></td></tr>
        </table>
        """;
    List<Map<String, Object>> htmlCourses = TimetableDocumentParser.parseHtmlTable(htmlWithMultiTitle);
    assertEquals(2, htmlCourses.size(), "应解析出多行表头+中文节次课程: " + htmlCourses);
    assertEquals(1, htmlCourses.get(0).get("startPeriod"));
    assertEquals(2, htmlCourses.get(0).get("endPeriod"));
    assertEquals(3, htmlCourses.get(1).get("startPeriod"));
    assertEquals(4, htmlCourses.get(1).get("endPeriod"));

    String mdPipe =
        """
        | 节次 | 星期一 | 星期二 | 星期三 | 星期四 | 星期五 |
        | --- | --- | --- | --- | --- | --- |
        | 1-2节 | 人工智能 1-16周 教一-401 | | | | |
        | 5-6节 | | | 计算机组成原理 1-16周 逸夫楼102 | | |
        """;
    OcrDocumentResult mdOcr = new OcrDocumentResult("PP-StructureV3", mdPipe, List.of(), "");
    Map<String, Object> mdRes =
        TimetableDocumentParser.parse(mdOcr, LocalDate.of(2026, 12, 28), null, 2);
    assertEquals(2, ((Number) mdRes.get("courseCount")).intValue(), "应解析 Markdown 管道表课表: " + mdRes.get("courses"));
  }
}
