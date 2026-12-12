package com.polarishb.pabal.messenger.infrastructure.realtime.ws.security;

import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomReadRepository;
import com.polarishb.pabal.messenger.domain.model.type.RoomStatus;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.messaging.access.intercept.MessageAuthorizationContext;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class RoomSubscriptionAuthorizationManager implements AuthorizationManager<MessageAuthorizationContext<?>> {

    private static final Pattern ROOM_TOPIC_PATTERN = Pattern.compile(
            "^/topic/tenants/([0-9a-fA-F\\-]+)/chat-rooms/([0-9a-fA-F\\-]+)/(events|typing)$"
    );

    private final ChatRoomReadRepository chatRoomReadRepository;
    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;

    @Override
    public AuthorizationResult authorize(
            Supplier<? extends Authentication> authenticationSupplier,
            MessageAuthorizationContext<?> context
    ) {
        String destination = SimpMessageHeaderAccessor.wrap(context.getMessage()).getDestination();
        return new AuthorizationDecision(canSubscribe(authenticationSupplier.get(), destination));
    }

    private boolean canSubscribe(Authentication authentication, String destination) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof PabalPrincipal principal)
                || destination == null) {
            return false;
        }

        Matcher matcher = ROOM_TOPIC_PATTERN.matcher(destination);
        if (!matcher.matches()) {
            return false;
        }

        UUID tenantId = parseUuid(matcher.group(1));
        UUID chatRoomId = parseUuid(matcher.group(2));
        if (chatRoomId == null || !principal.tenantId().equals(tenantId)) {
            return false;
        }

        return isActiveRoom(tenantId, chatRoomId) && isActiveMember(tenantId, chatRoomId, principal.userId());
    }

    private boolean isActiveRoom(UUID tenantId, UUID chatRoomId) {
        return chatRoomReadRepository.findByTenantIdAndId(tenantId, chatRoomId)
                .filter(room -> room.status() == RoomStatus.ACTIVE)
                .isPresent();
    }

    private boolean isActiveMember(UUID tenantId, UUID chatRoomId, UUID userId) {
        return chatRoomMemberReadRepository.findByTenantIdAndChatRoomIdAndUserId(tenantId, chatRoomId, userId)
                .filter(member -> member.leftAt() == null)
                .isPresent();
    }

    private UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
