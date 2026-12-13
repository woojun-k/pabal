package com.polarishb.pabal.messenger.infrastructure.config;

import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompReactorNettyCodec;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * 애플리케이션과 클라이언트가 쓰는 destination을 RabbitMQ가 받는 형식으로 relay 연결에서만 바꾼다.
 *
 * <p>RabbitMQ는 topic 이름 안의 {@code /}를 거부하고, {@code /queue}는 세션이 끝나도 남는 durable queue를 만든다.
 * 그래서 topic 구분자는 {@code .}으로, queue는 자동 삭제되는 {@code amq.direct} 구독으로 바꾼다.
 * 구독 인가는 변환 전 destination을 기준으로 하므로 이 변환은 relay 바깥으로 드러나면 안 된다.
 */
final class RabbitMqStompCodec extends StompReactorNettyCodec {

    private static final String TOPIC_PREFIX = "/topic/";
    private static final String QUEUE_PREFIX = "/queue/";
    private static final String DIRECT_EXCHANGE_PREFIX = "/exchange/amq.direct/";

    @Override
    protected ByteBuffer encodeInternal(Message<byte[]> message) {
        String destination = StompHeaderAccessor.getFirstNativeHeader(
                StompHeaders.DESTINATION,
                message.getHeaders()
        );
        if (destination == null) {
            return super.encodeInternal(message);
        }

        StompHeaderAccessor headers = StompHeaderAccessor.wrap(message);
        headers.setNativeHeader(StompHeaders.DESTINATION, toBroker(destination));
        return super.encodeInternal(MessageBuilder.createMessage(message.getPayload(), headers.getMessageHeaders()));
    }

    @Override
    protected List<Message<byte[]>> decodeInternal(ByteBuffer buffer) {
        List<Message<byte[]>> messages = super.decodeInternal(buffer);
        messages.forEach(this::restoreDestination);
        return messages;
    }

    private void restoreDestination(Message<byte[]> message) {
        StompHeaderAccessor headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (headers != null && headers.getDestination() != null) {
            String destination = fromBroker(headers.getDestination());
            headers.setDestination(destination);
            headers.setNativeHeader(StompHeaders.DESTINATION, destination);
        }
    }

    static String toBroker(String destination) {
        if (destination.startsWith(TOPIC_PREFIX)) {
            return TOPIC_PREFIX + destination.substring(TOPIC_PREFIX.length()).replace('/', '.');
        }
        if (destination.startsWith(QUEUE_PREFIX)) {
            return DIRECT_EXCHANGE_PREFIX + destination.substring(QUEUE_PREFIX.length());
        }
        return destination;
    }

    static String fromBroker(String destination) {
        if (destination.startsWith(TOPIC_PREFIX)) {
            return TOPIC_PREFIX + destination.substring(TOPIC_PREFIX.length()).replace('.', '/');
        }
        if (destination.startsWith(DIRECT_EXCHANGE_PREFIX)) {
            return QUEUE_PREFIX + destination.substring(DIRECT_EXCHANGE_PREFIX.length());
        }
        return destination;
    }
}
