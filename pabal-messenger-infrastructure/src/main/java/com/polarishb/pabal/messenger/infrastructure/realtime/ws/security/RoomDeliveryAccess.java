package com.polarishb.pabal.messenger.infrastructure.realtime.ws.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomReadRepository;
import com.polarishb.pabal.messenger.infrastructure.config.WebsocketRoomAccessProperties;
import com.polarishb.pabal.messenger.infrastructure.realtime.ws.RoomTopic;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 이미 구독한 사용자에게 방 이벤트를 계속 전달해도 되는지 판단한다.
 *
 * <p>구독은 한 번만 인가되므로 전달 시점에 다시 확인해야 탈퇴나 비활성화가 반영된다. 허용 결과만 짧게 캐시한다.
 * 이 인스턴스에서 일어난 탈퇴는 즉시 제거하고, 다른 인스턴스의 탈퇴와 사용자 비활성화는 재확인 주기 안에 반영된다.
 */
@Component
public class RoomDeliveryAccess {

    private static final int MAX_CACHED_GRANTS = 100_000;

    private final ChatRoomReadRepository chatRoomReadRepository;
    private final RoomMemberAccess roomMemberAccess;
    private final Cache<Grant, Boolean> grants;

    public RoomDeliveryAccess(
            ChatRoomReadRepository chatRoomReadRepository,
            RoomMemberAccess roomMemberAccess,
            WebsocketRoomAccessProperties properties
    ) {
        this.chatRoomReadRepository = chatRoomReadRepository;
        this.roomMemberAccess = roomMemberAccess;
        this.grants = Caffeine.newBuilder()
                .expireAfterWrite(properties.recheckInterval())
                .maximumSize(MAX_CACHED_GRANTS)
                .build();
    }

    public boolean isAllowed(RoomTopic room, UUID userId) {
        return grants.get(new Grant(room, userId), this::loadGrant) != null;
    }

    public void revoke(RoomTopic room, UUID userId) {
        grants.invalidate(new Grant(room, userId));
    }

    private Boolean loadGrant(Grant grant) {
        return chatRoomReadRepository.findByTenantIdAndId(grant.room().tenantId(), grant.room().chatRoomId())
                .filter(room -> roomMemberAccess.isActiveMember(room, grant.userId()))
                .map(room -> Boolean.TRUE)
                .orElse(null);
    }

    private record Grant(RoomTopic room, UUID userId) {
    }
}
