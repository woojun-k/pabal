package com.polarishb.pabal.messenger.infrastructure.realtime.ws.security;

import com.polarishb.pabal.messenger.infrastructure.realtime.ws.destination.RoomTopic;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
public class RoomDeliveryInterceptor implements ExecutorChannelInterceptor {

    private final RoomDeliveryAccess roomDeliveryAccess;
    private final Map<String, PabalPrincipal> principals = new ConcurrentHashMap<>();

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        principals.put(
                SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders()),
                PabalPrincipal.require(event.getUser())
        );
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        principals.remove(event.getSessionId());
    }

    @Override
    public Message<?> beforeHandle(Message<?> message, MessageChannel channel, MessageHandler handler) {
        if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders()) != SimpMessageType.MESSAGE) {
            return message;
        }
        Optional<RoomTopic> room = RoomTopic.parse(SimpMessageHeaderAccessor.getDestination(message.getHeaders()));
        if (room.isEmpty()) {
            return message;
        }

        String sessionId = SimpMessageHeaderAccessor.getSessionId(message.getHeaders());
        PabalPrincipal principal = sessionId == null ? null : principals.get(sessionId);
        return principal != null && roomDeliveryAccess.isAllowed(room.get(), principal.userId()) ? message : null;
    }
}
