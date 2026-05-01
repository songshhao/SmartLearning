package com.smartlearing.smartlearning.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
/**
 * 文件说明：Web MVC 配置类，补充跨域、静态资源或其他 Web 层通用设置。
 */

@Configuration
public class WebConfig implements WebMvcConfigurer {

  @Override
  // 映射上传文件的静态访问路径。
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    // 配置上传文件的访问路径映射
    registry.addResourceHandler("/uploads/**")
        .addResourceLocations("file:uploads/");
  }
}
