package com.smartlearing.smartlearning.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
/**
 * 文件说明：配置 Swagger / Springdoc / Knife4j 的接口文档元信息。
 */

@Configuration
public class OpenApiConfig {

  @Bean
  public OpenAPI customOpenAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("SmartLC API 文档")
            .version("1.0.0")
            .description("SmartLearning 平台后端 API 文档")
            .contact(new Contact().name("SmartLearning Team")))
        .components(new Components()
            .addSecuritySchemes("bearerAuth", new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")))
        .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
  }

  /**
   * 为所有接口增加一个可编辑的 Authorization 头输入框，便于在 Knife4j 页面直接填入 Bearer token。
   */
  @Bean
  public OpenApiCustomizer addAuthorizationHeaderParameter() {
    return openApi -> {
      if (openApi.getPaths() == null)
        return;
      openApi.getPaths().values().forEach(pathItem -> pathItem.readOperations().forEach(op -> {
        if (op.getParameters() == null) {
          op.setParameters(new java.util.ArrayList<>());
        }
        boolean exists = op.getParameters().stream().anyMatch(p -> "Authorization".equalsIgnoreCase(p.getName()));
        if (!exists) {
          io.swagger.v3.oas.models.parameters.Parameter authHeader = new io.swagger.v3.oas.models.parameters.Parameter();
          authHeader.setName("Authorization");
          authHeader.setIn("header");
          authHeader.setRequired(false);
          io.swagger.v3.oas.models.media.StringSchema schema = new io.swagger.v3.oas.models.media.StringSchema();
          schema.setExample("Bearer eyJhbGciOi...");
          authHeader.setSchema(schema);
          op.getParameters().add(0, authHeader);
        }
      }));
    };
  }
}
