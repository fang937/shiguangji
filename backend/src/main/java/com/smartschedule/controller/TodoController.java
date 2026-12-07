package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.PageResult;
import com.smartschedule.common.Result;
import com.smartschedule.dto.TodoCreateRequest;
import com.smartschedule.dto.TodoQuery;
import com.smartschedule.dto.TodoUpdateRequest;
import com.smartschedule.entity.Todo;
import com.smartschedule.service.TodoService;
import java.util.List;
import javax.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/todo")
public class TodoController {

  private final TodoService todoService;

  public TodoController(TodoService todoService) {
    this.todoService = todoService;
  }

  @PostMapping
  public Result<Todo> create(@Valid @RequestBody TodoCreateRequest request) {
    return Result.ok(todoService.create(StpUtil.getLoginIdAsLong(), request));
  }

  @GetMapping
  public Result<PageResult<Todo>> page(TodoQuery query) {
    return Result.ok(todoService.page(StpUtil.getLoginIdAsLong(), query));
  }

  @GetMapping("/tags")
  public Result<List<String>> tags() {
    return Result.ok(List.of("学习", "生活", "工作", "出行"));
  }

  @GetMapping("/{id}")
  public Result<Todo> get(@PathVariable Long id) {
    return Result.ok(todoService.get(StpUtil.getLoginIdAsLong(), id));
  }

  @PutMapping("/{id}")
  public Result<Todo> update(@PathVariable Long id, @RequestBody TodoUpdateRequest request) {
    return Result.ok(todoService.update(StpUtil.getLoginIdAsLong(), id, request));
  }

  @DeleteMapping("/{id}")
  public Result<Void> delete(@PathVariable Long id) {
    todoService.delete(StpUtil.getLoginIdAsLong(), id);
    return Result.ok();
  }

  @PostMapping("/{id}/complete")
  public Result<Todo> complete(@PathVariable Long id) {
    return Result.ok(todoService.complete(StpUtil.getLoginIdAsLong(), id));
  }

  @PostMapping("/{id}/postpone")
  public Result<Todo> postpone(
      @PathVariable Long id, @RequestParam(defaultValue = "30") int minutes) {
    return Result.ok(todoService.postpone(StpUtil.getLoginIdAsLong(), id, minutes));
  }

  @PostMapping("/{id}/abandon")
  public Result<Todo> abandon(@PathVariable Long id) {
    return Result.ok(todoService.abandon(StpUtil.getLoginIdAsLong(), id));
  }
}
