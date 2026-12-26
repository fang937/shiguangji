package com.smartschedule.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.UserMapper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Sa-Token 登录校验与角色权限 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

  private final UserMapper userMapper;

  public SaTokenConfig(UserMapper userMapper) {
    this.userMapper = userMapper;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry
        .addInterceptor(
            new SaInterceptor(
                handler -> {
                  // 放行 CORS 预检请求
                  if (!"OPTIONS".equalsIgnoreCase(SaHolder.getRequest().getMethod())) {
                    StpUtil.checkLogin();
                  }
                }))
        .addPathPatterns("/api/**")
        .excludePathPatterns(
            "/api/auth/**",
            "/api/health",
            "/api/app/version/check",
            "/api/app/release/download/**");
  }

  /** 角色数据源：普通用户 user，管理员 admin */
  @Bean
  public StpInterface stpInterface() {
    return new StpInterface() {
      @Override
      public List<String> getPermissionList(Object loginId, String loginType) {
        return new ArrayList<>();
      }

      @Override
      public List<String> getRoleList(Object loginId, String loginType) {
        User user = userMapper.selectById(Long.valueOf(loginId.toString()));
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
          return Collections.emptyList();
        }
        return user.getRole() != null && user.getRole() == 1
            ? Collections.singletonList("admin")
            : Collections.singletonList("user");
      }
    };
  }
}
