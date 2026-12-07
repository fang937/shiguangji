package com.smartschedule;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** AI 智能行程协同 - 后端服务启动类 */
@EnableScheduling
@MapperScan("com.smartschedule.mapper")
@SpringBootApplication
public class SmartScheduleApplication {

  public static void main(String[] args) {
    SpringApplication.run(SmartScheduleApplication.class, args);
  }
}
