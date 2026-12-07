package com.smartschedule.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartschedule.entity.Schedule;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ScheduleMapper extends BaseMapper<Schedule> {}
