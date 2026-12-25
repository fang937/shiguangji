package com.smartschedule.service;

import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.smartschedule.ai.ParsedTodo;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Constants;
import com.smartschedule.common.PageResult;
import com.smartschedule.dto.TodoCreateRequest;
import com.smartschedule.dto.TodoQuery;
import com.smartschedule.dto.TodoUpdateRequest;
import com.smartschedule.entity.Todo;
import com.smartschedule.mapper.TodoMapper;
import com.smartschedule.util.RRuleUtil;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 待办业务：去重合并、周期任务、完成闭环 */
@Service
public class TodoService {

  private static final int RECURRING_INSTANCE_COUNT = 4;

  private final TodoMapper todoMapper;

  public TodoService(TodoMapper todoMapper) {
    this.todoMapper = todoMapper;
  }

  /** 新建待办。基于标题+时间+地点指纹去重，同一事项重复通知只保留一条。 */
  @Transactional(rollbackFor = Exception.class)
  public Todo create(Long userId, TodoCreateRequest request) {
    validateTime(request.getStartTime(), request.getDeadline());
    String fingerprint =
        fingerprint(
            request.getTitle(),
            request.getStartTime(),
            request.getDeadline(),
            request.getLocation());
    Todo existing =
        todoMapper.selectOne(
            Wrappers.<Todo>lambdaQuery()
                .eq(Todo::getUserId, userId)
                .eq(Todo::getHashFingerprint, fingerprint)
                .ne(Todo::getStatus, Constants.TODO_ABANDONED)
                .orderByDesc(Todo::getId)
                .last("limit 1"));
    if (existing != null) {
      // 去重合并：补充缺失的截止时间/地点
      boolean changed = false;
      if (existing.getDeadline() == null && request.getDeadline() != null) {
        existing.setDeadline(request.getDeadline());
        changed = true;
      }
      if (!StringUtils.hasText(existing.getLocation())
          && StringUtils.hasText(request.getLocation())) {
        existing.setLocation(request.getLocation());
        changed = true;
      }
      if (changed) {
        todoMapper.updateById(existing);
      }
      return existing;
    }

    Todo todo = new Todo();
    todo.setUserId(userId);
    todo.setTitle(request.getTitle());
    todo.setDescription(request.getDescription());
    todo.setLocation(request.getLocation());
    todo.setLongitude(request.getLongitude());
    todo.setLatitude(request.getLatitude());
    todo.setStartTime(request.getStartTime());
    todo.setDeadline(request.getDeadline());
    todo.setTag(request.getTag());
    todo.setPriority(request.getPriority() == null ? 2 : request.getPriority());
    todo.setStatus(Constants.TODO_PENDING);
    todo.setConfidence(request.getConfidence() == null ? 1 : request.getConfidence());
    todo.setSource(request.getSource() == null ? 2 : request.getSource());
    todo.setRrule(request.getRrule());
    todo.setHashFingerprint(fingerprint);
    todoMapper.insert(todo);

    if (StringUtils.hasText(request.getRrule())) {
      generateRecurringInstances(todo);
    }
    return todo;
  }

  /** 由 AI 解析结果创建待办 */
  public Todo createFromParsed(Long userId, ParsedTodo parsed, Integer source) {
    TodoCreateRequest request = new TodoCreateRequest();
    request.setTitle(parsed.getTitle());
    request.setDescription(parsed.getDescription());
    request.setLocation(parsed.getLocation());
    request.setStartTime(parsed.getStartTime());
    request.setDeadline(parsed.getDeadline());
    request.setTag(parsed.getTag());
    request.setConfidence(parsed.getConfidence());
    request.setSource(source == null ? 1 : source);
    return create(userId, request);
  }

  public PageResult<Todo> page(Long userId, TodoQuery query) {
    boolean multiStatus = query.getStatuses() != null && !query.getStatuses().isEmpty();
    LambdaQueryWrapper<Todo> wrapper =
        Wrappers.<Todo>lambdaQuery()
            .eq(Todo::getUserId, userId)
            .eq(!multiStatus && query.getStatus() != null, Todo::getStatus, query.getStatus())
            .in(multiStatus, Todo::getStatus, query.getStatuses())
            .eq(StringUtils.hasText(query.getTag()), Todo::getTag, query.getTag())
            .like(StringUtils.hasText(query.getKeyword()), Todo::getTitle, query.getKeyword())
            .ge(
                query.getStartDate() != null,
                Todo::getStartTime,
                query.getStartDate() == null ? null : query.getStartDate().atStartOfDay())
            .lt(
                query.getEndDate() != null,
                Todo::getStartTime,
                query.getEndDate() == null ? null : query.getEndDate().plusDays(1).atStartOfDay());
    if ("recent".equalsIgnoreCase(query.getSort())) {
      // 最近创建优先：首页待办速览使用，新建的待办（含未来日期）能立即展示
      wrapper.orderByDesc(Todo::getId);
    } else {
      wrapper
          .orderByDesc(Todo::getPriority)
          .orderByAsc(Todo::getDeadline)
          .orderByDesc(Todo::getId);
    }
    Page<Todo> page =
        todoMapper.selectPage(new Page<>(query.getCurrent(), query.getSize()), wrapper);
    return PageResult.of(page);
  }

  public Todo get(Long userId, Long id) {
    Todo todo = todoMapper.selectById(id);
    if (todo == null || !Objects.equals(todo.getUserId(), userId)) {
      throw new BusinessException("待办不存在");
    }
    return todo;
  }

  public Todo update(Long userId, Long id, TodoUpdateRequest request) {
    Todo todo = get(userId, id);
    if (StringUtils.hasText(request.getTitle())) {
      todo.setTitle(request.getTitle());
    }
    if (request.getDescription() != null) {
      todo.setDescription(request.getDescription());
    }
    if (request.getLocation() != null) {
      todo.setLocation(request.getLocation());
    }
    if (request.getLongitude() != null) {
      todo.setLongitude(request.getLongitude());
    }
    if (request.getLatitude() != null) {
      todo.setLatitude(request.getLatitude());
    }
    if (Boolean.TRUE.equals(request.getClearTime())) {
      todo.setStartTime(null);
      todo.setDeadline(null);
      todoMapper.update(
          null,
          Wrappers.<Todo>lambdaUpdate()
              .eq(Todo::getId, id)
              .set(Todo::getStartTime, null)
              .set(Todo::getDeadline, null));
    } else {
      if (request.getStartTime() != null) {
        todo.setStartTime(request.getStartTime());
      }
      if (request.getDeadline() != null) {
        todo.setDeadline(request.getDeadline());
      }
    }
    if (request.getTag() != null) {
      todo.setTag(request.getTag());
    }
    if (request.getPriority() != null) {
      todo.setPriority(request.getPriority());
    }
    if (request.getStatus() != null) {
      todo.setStatus(request.getStatus());
    }
    if (request.getRrule() != null) {
      todo.setRrule(request.getRrule());
    }
    validateTime(todo.getStartTime(), todo.getDeadline());
    todo.setHashFingerprint(
        fingerprint(todo.getTitle(), todo.getStartTime(), todo.getDeadline(), todo.getLocation()));
    todoMapper.updateById(todo);
    return todo;
  }

  public void delete(Long userId, Long id) {
    get(userId, id);
    todoMapper.deleteById(id);
  }

  public Todo complete(Long userId, Long id) {
    Todo todo = get(userId, id);
    todo.setStatus(Constants.TODO_DONE);
    todo.setCompletedTime(LocalDateTime.now());
    todoMapper.updateById(todo);
    return todo;
  }

  public Todo postpone(Long userId, Long id, int minutes) {
    Todo todo = get(userId, id);
    todo.setStatus(Constants.TODO_POSTPONED);
    if (todo.getStartTime() != null) {
      todo.setStartTime(todo.getStartTime().plusMinutes(minutes));
    }
    if (todo.getDeadline() != null) {
      todo.setDeadline(todo.getDeadline().plusMinutes(minutes));
    }
    todo.setHashFingerprint(
        fingerprint(todo.getTitle(), todo.getStartTime(), todo.getDeadline(), todo.getLocation()));
    todoMapper.updateById(todo);
    return todo;
  }

  public Todo abandon(Long userId, Long id) {
    Todo todo = get(userId, id);
    todo.setStatus(Constants.TODO_ABANDONED);
    todoMapper.updateById(todo);
    return todo;
  }

  public List<Todo> listByDate(Long userId, java.time.LocalDate date) {
    return todoMapper.selectList(
        Wrappers.<Todo>lambdaQuery()
            .eq(Todo::getUserId, userId)
            // 延期后的任务仍属于待办范畴，参与排程
            .in(Todo::getStatus, List.of(Constants.TODO_PENDING, Constants.TODO_POSTPONED))
            .and(
                w ->
                    w.ge(Todo::getStartTime, date.atStartOfDay())
                        .lt(Todo::getStartTime, date.plusDays(1).atStartOfDay())
                        .or()
                        .ge(Todo::getDeadline, date.atStartOfDay())
                        .lt(Todo::getDeadline, date.plusDays(1).atStartOfDay())
                        .or(u -> u.isNull(Todo::getStartTime).isNull(Todo::getDeadline)))
            .orderByDesc(Todo::getPriority)
            .orderByAsc(Todo::getDeadline));
  }

  private void generateRecurringInstances(Todo parent) {
    LocalDateTime base =
        parent.getStartTime() != null ? parent.getStartTime() : parent.getDeadline();
    if (base == null) {
      return;
    }
    Duration duration =
        parent.getStartTime() != null && parent.getDeadline() != null
            ? Duration.between(parent.getStartTime(), parent.getDeadline())
            : null;
    for (LocalDateTime occurrence :
        RRuleUtil.generate(parent.getRrule(), base, RECURRING_INSTANCE_COUNT)) {
      Todo instance = new Todo();
      instance.setUserId(parent.getUserId());
      instance.setTitle(parent.getTitle());
      instance.setDescription(parent.getDescription());
      instance.setLocation(parent.getLocation());
      instance.setLongitude(parent.getLongitude());
      instance.setLatitude(parent.getLatitude());
      instance.setTag(parent.getTag());
      instance.setPriority(parent.getPriority());
      instance.setStatus(Constants.TODO_PENDING);
      instance.setConfidence(parent.getConfidence());
      instance.setSource(parent.getSource());
      instance.setParentId(parent.getId());
      if (parent.getStartTime() != null) {
        instance.setStartTime(occurrence);
        instance.setDeadline(duration == null ? null : occurrence.plus(duration));
      } else {
        instance.setDeadline(occurrence);
      }
      instance.setHashFingerprint(
          fingerprint(
              instance.getTitle(),
              instance.getStartTime(),
              instance.getDeadline(),
              instance.getLocation()));
      todoMapper.insert(instance);
    }
  }

  /** 去重指纹：标题 + 时间 + 地点 */
  public static String fingerprint(
      String title, LocalDateTime startTime, LocalDateTime deadline, String location) {
    String raw =
        (title == null ? "" : title.trim().toLowerCase())
            + "|"
            + (startTime == null ? "" : startTime)
            + "|"
            + (deadline == null ? "" : deadline)
            + "|"
            + (location == null ? "" : location.trim().toLowerCase());
    return DigestUtil.md5Hex(raw);
  }

  /** 截止时间不得早于开始时间 */
  private void validateTime(LocalDateTime startTime, LocalDateTime deadline) {
    if (startTime != null && deadline != null && deadline.isBefore(startTime)) {
      throw new BusinessException("截止时间不能早于开始时间");
    }
  }
}
