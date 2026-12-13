package com.polarishb.pabal.messenger.infrastructure.config;

import com.polarishb.pabal.messenger.infrastructure.realtime.ws.security.RoomDeliveryInterceptor;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.broker.OrderedMessageChannelDecorator;
import org.springframework.messaging.support.ExecutorSubscribableChannel;

@Configuration
public class RoomDeliveryChannelConfig {

    /**
     * 전달 순서를 유지하면 Spring의 interceptor가 한 메시지를 처리한 뒤 같은 session의 다음 메시지를 보낸다.
     * 권한 검사가 그보다 먼저 등록되면, 검사에서 메시지를 버렸을 때 다음 메시지로 넘어가지 못해 session이 멈춘다.
     * 그래서 WebSocketMessageBrokerConfigurer로 등록하지 않고 Spring의 interceptor 뒤에 추가한다.
     */
    @Bean
    SmartInitializingSingleton roomDeliveryInterceptorRegistrar(
            @Qualifier("clientOutboundChannel") ExecutorSubscribableChannel clientOutboundChannel,
            RoomDeliveryInterceptor roomDeliveryInterceptor
    ) {
        return () -> {
            OrderedMessageChannelDecorator.configureInterceptor(clientOutboundChannel, true);
            clientOutboundChannel.addInterceptor(roomDeliveryInterceptor);
        };
    }
}
