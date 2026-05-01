package com.smartlearing.smartlearning.config;

import com.smartlearing.smartlearning.interrupt.JwtHandshakeHandler;
import com.smartlearing.smartlearning.interrupt.JwtHandshakeInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
/**
 * 文件说明：注册消息 WebSocket 端点，并挂接 JWT 握手拦截与用户解析逻辑。
 */

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

  @Value("${jwt.secret}")
  private String jwtSecret;

  @Override
  // 注册 WebSocket STOMP 连接端点并挂接握手鉴权。
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    registry.addEndpoint("/ws/connect")
        .setAllowedOriginPatterns("*")
        .addInterceptors(jwtHandshakeInterceptor())
        .setHandshakeHandler(jwtHandshakeHandler())
        .withSockJS();
  }

  @Override
  // 配置消息代理前缀、用户队列和应用前缀。
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    registry.enableSimpleBroker("/topic", "/queue");
    registry.setUserDestinationPrefix("/user");
    registry.setApplicationDestinationPrefixes("/app");
  }

  @Bean
  // 注册 JWT 握手拦截器。
  public JwtHandshakeInterceptor jwtHandshakeInterceptor() {
    return new JwtHandshakeInterceptor(jwtSecret);
  }

  @Bean
  // 注册 JWT 握手处理器，把连接主体映射成用户身份。
  public JwtHandshakeHandler jwtHandshakeHandler() {
    return new JwtHandshakeHandler(jwtSecret);
  }
}
