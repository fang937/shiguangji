package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.ai.AiParseService;
import com.smartschedule.ai.ParsedTodo;
import com.smartschedule.common.Result;
import com.smartschedule.dto.ParseTextRequest;
import com.smartschedule.entity.Todo;
import com.smartschedule.service.TodoService;
import java.util.List;
import java.util.Map;
import javax.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** AI 解析：通知文本 / 语音转文本 -> 结构化待办 / 多条日程 */
@RestController
@RequestMapping("/api/ai")
public class AiController {

  private final AiParseService aiParseService;
  private final TodoService todoService;

  public AiController(AiParseService aiParseService, TodoService todoService) {
    this.aiParseService = aiParseService;
    this.todoService = todoService;
  }

  /** 仅解析，不落库（低置信度时 APP 弹窗让用户确认） */
  @PostMapping("/parse")
  public Result<ParsedTodo> parse(@Valid @RequestBody ParseTextRequest request) {
    return Result.ok(aiParseService.parse(request.getText()));
  }

  /** 批量解析多条日程/待办（支持长文本与语音转写文本拆条、日期继承、时间段提取） */
  @PostMapping("/parse-batch")
  public Result<List<ParsedTodo>> parseBatch(@Valid @RequestBody ParseTextRequest request) {
    return Result.ok(aiParseService.parseBatch(request.getText()));
  }

  /** 云端语音转写（OpenAI 兼容 ASR 兜底，未配置密钥时返回明确提示） */
  @PostMapping(value = "/speech-to-text", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Result<Map<String, Object>> speechToText(@RequestParam("file") MultipartFile file) {
    String text = aiParseService.transcribeAudio(file);
    return Result.ok(Map.of("text", text));
  }

  /** 自然语言一句话建待办 */
  @PostMapping("/todo")
  public Result<Todo> createTodo(@Valid @RequestBody ParseTextRequest request) {
    ParsedTodo parsed = aiParseService.parse(request.getText());
    return Result.ok(todoService.createFromParsed(StpUtil.getLoginIdAsLong(), parsed, 3));
  }
}
