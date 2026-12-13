package com.polarishb.pabal.messenger.application.query.handler;

import com.polarishb.pabal.common.cqrs.QueryHandler;
import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.query.input.ListRoomMembersQuery;
import com.polarishb.pabal.messenger.application.query.output.RoomMemberDto;
import com.polarishb.pabal.messenger.application.service.ChatRoomReadAccessSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ListRoomMembersHandler implements QueryHandler<ListRoomMembersQuery, List<RoomMemberDto>> {

    private final ChatRoomReadAccessSupport chatRoomReadAccessSupport;
    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;

    @Override
    @Transactional(readOnly = true)
    public List<RoomMemberDto> handle(ListRoomMembersQuery query) {
        UUID workspaceId = chatRoomReadAccessSupport.loadReadableActiveMember(
                query.tenantId(),
                query.chatRoomId(),
                query.userId()
        ).room().workspaceIdOrNull();

        Set<UUID> memberIds = Set.copyOf(
                chatRoomMemberReadRepository.findActiveUserIds(query.tenantId(), query.chatRoomId())
        );
        Set<UUID> eligibleIds = participantDirectoryPort.findTenantMemberIds(query.tenantId(), memberIds);
        if (workspaceId != null) {
            eligibleIds = participantDirectoryPort.findWorkspaceMemberIds(query.tenantId(), workspaceId, eligibleIds);
        }

        return participantDirectoryPort.findDisplayNames(query.tenantId(), eligibleIds).entrySet().stream()
                .map(member -> new RoomMemberDto(member.getKey(), member.getValue()))
                .sorted(Comparator.comparing(RoomMemberDto::name).thenComparing(RoomMemberDto::userId))
                .toList();
    }
}
