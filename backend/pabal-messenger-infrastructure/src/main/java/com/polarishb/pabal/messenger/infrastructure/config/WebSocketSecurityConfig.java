package com.polarishb.pabal.messenger.infrastructure.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.SpringAuthorizationEventPublisher;
import org.springframework.security.messaging.access.intercept.AuthorizationChannelInterceptor;
import org.springframework.security.messaging.context.SecurityContextChannelInterceptor;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * {@code @EnableWebSocketSecurity}는 CONNECT에 CSRF token을 요구하므로 쓰지 않는다.
 * 이 앱은 쿠키가 아니라 CONNECT의 bearer token으로 인증하고 HTTP session과 CSRF token을 만들지 않는다.
 */
@Configuration
@RequiredArgsConstructor
public class WebSocketSecurityConfig implements WebSocketMessageBrokerConfigurer {

    private final ApplicationContext applicationContext;
    private final AuthorizationManager<Message<?>> messageAuthorizationManager;

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        AuthorizationChannelInterceptor authorization =
                new AuthorizationChannelInterceptor(messageAuthorizationManager);

        authorization.setAuthorizationEventPublisher(
                new SpringAuthorizationEventPublisher(applicationContext)
        );

        registration.interceptors(
                new SecurityContextChannelInterceptor(),
                authorization
        );
    }
}
