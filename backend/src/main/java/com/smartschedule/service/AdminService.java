package com.smartschedule.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Constants;
import com.smartschedule.common.PageResult;
import com.smartschedule.entity.AccessLog;
import com.smartschedule.entity.SysConfig;
import com.smartschedule.entity.Todo;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.AccessLogMapper;
import com.smartschedule.mapper.ScheduleMapper;
import com.smartschedule.mapper.SysConfigMapper;
import com.smartschedule.mapper.TodoMapper;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.vo.StatsVO;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Web 管理后台：只读看板、用户列表、日志审计、运营配置 */
@Service
public class AdminService {

  private final UserMapper userMapper;
  private final TodoMapper todoMapper;
  private final ScheduleMapper scheduleMapper;
  private final AccessLogMapper accessLogMapper;
  private final SysConfigMapper sysConfigMapper;

  public AdminService(
      UserMapper userMapper,
      TodoMapper todoMapper,
      ScheduleMapper scheduleMapper,
      AccessLogMapper accessLogMapper,
      SysConfigMapper sysConfigMapper) {
    this.userMapper = userMapper;
    this.todoMapper = todoMapper;
    this.scheduleMapper = scheduleMapper;
    this.accessLogMapper = accessLogMapper;
    this.sysConfigMapper = sysConfigMapper;
  }

  public StatsVO stats() {
    StatsVO vo = new StatsVO();
    vo.setUserCount(userMapper.selectCount(null));
    vo.setTodoCount(todoMapper.selectCount(null));
    vo.setScheduleCount(scheduleMapper.selectCount(null));
    vo.setAccessLogCount(accessLogMapper.selectCount(null));

    long validTodos =
        todoMapper.selectCount(
            Wrappers.<Todo>lambdaQuery().ne(Todo::getStatus, Constants.TODO_ABANDONED));
    long highConfidence =
        todoMapper.selectCount(
            Wrappers.<Todo>lambdaQuery()
                .eq(Todo::getConfidence, 1)
                .ne(Todo::getStatus, Constants.TODO_ABANDONED));
    vo.setAiSuccessRate(
        validTodos == 0 ? 0 : Math.round(highConfidence * 10000.0 / validTodos) / 100.0);

    List<AccessLog> activeLogs =
        accessLogMapper.selectList(
            Wrappers.<AccessLog>query()
                .select("DISTINCT visitor_id")
                .isNotNull("visitor_id")
                .ge("create_time", LocalDate.now().atStartOfDay()));
    vo.setActiveUserCount(
        activeLogs.stream()
            .map(AccessLog::getVisitorId)
            .filter(Objects::nonNull)
            .distinct()
            .count());
    return vo;
  }

  public PageResult<User> pageUsers(String keyword, long current, long size) {
    // 关键字去掉首尾空格，避免复制粘贴带空格时匹配不到
    String trimmed = keyword == null ? null : keyword.trim();
    LambdaQueryWrapper<User> wrapper =
        Wrappers.<User>lambdaQuery()
            .and(
                StringUtils.hasText(trimmed),
                w -> w.like(User::getPhone, trimmed).or().like(User::getNickname, trimmed))
            .orderByDesc(User::getId);
    Page<User> page = userMapper.selectPage(new Page<>(current, size), wrapper);
    return PageResult.of(page);
  }

  public PageResult<AccessLog> pageLogs(long current, long size) {
    Page<AccessLog> page =
        accessLogMapper.selectPage(
            new Page<>(current, size),
            Wrappers.<AccessLog>lambdaQuery().orderByDesc(AccessLog::getId));
    return PageResult.of(page);
  }

  public List<SysConfig> listConfigs() {
    return sysConfigMapper.selectList(
        Wrappers.<SysConfig>lambdaQuery().orderByAsc(SysConfig::getConfigKey));
  }

  public SysConfig updateConfig(String key, String value) {
    if (!StringUtils.hasText(key)) {
      throw new BusinessException("配置项不能为空");
    }
    SysConfig config =
        sysConfigMapper.selectOne(
            Wrappers.<SysConfig>lambdaQuery().eq(SysConfig::getConfigKey, key).last("limit 1"));
    if (config == null) {
      config = new SysConfig();
      config.setConfigKey(key);
      config.setConfigValue(value);
      sysConfigMapper.insert(config);
    } else {
      config.setConfigValue(value);
      sysConfigMapper.updateById(config);
    }
    return config;
  }
}
