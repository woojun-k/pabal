package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.domain.policy.MentionToken;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** 여러 본문에서 멘션한 사용자의 이름을 한 번에 찾는다. */
@Component
@RequiredArgsConstructor
public class MentionNameSupport {

    private final RoomParticipantDirectoryPort participantDirectoryPort;

    public Map<UUID, String> findNames(UUID tenantId, Collection<String> contents) {
        Set<UUID> userIds = contents.stream()
                .flatMap(content -> MentionToken.findUserIds(content).stream())
                .collect(Collectors.toSet());
        return userIds.isEmpty() ? Map.of() : participantDirectoryPort.findDisplayNames(tenantId, userIds);
    }
}
