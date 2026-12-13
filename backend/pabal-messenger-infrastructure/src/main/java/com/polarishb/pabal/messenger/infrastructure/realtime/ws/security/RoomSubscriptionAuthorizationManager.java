package com.polarishb.pabal.messenger.infrastructure.realtime.ws.security;

import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomReadRepository;
import com.polarishb.pabal.messenger.domain.model.type.RoomStatus;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.destination.RoomTopic;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.messaging.access.intercept.MessageAuthorizationContext;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

@Component
@RequiredArgsConstructor
public class RoomSubscriptionAuthorizationManager implements AuthorizationManager<MessageAuthorizationContext<?>> {

    private final ChatRoomReadRepository chatRoomReadRepository;
    private final RoomMemberAccess roomMemberAccess;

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
                || !(authentication.getPrincipal() instanceof PabalPrincipal principal)) {
            return false;
        }

        return RoomTopic.parse(destination)
                .filter(topic -> topic.tenantId().equals(principal.tenantId()))
                .flatMap(topic -> chatRoomReadRepository.findByTenantIdAndId(topic.tenantId(), topic.chatRoomId()))
                .filter(room -> room.status() == RoomStatus.ACTIVE)
                .filter(room -> roomMemberAccess.isActiveMember(room, principal.userId()))
                .isPresent();
    }
}
