package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.ReturnDirectPartnerCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.service.RoomMembership;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 1:1 대화방에서 나간 상대를 다시 참여시킨다. 다른 방이거나 상대가 나가지 않았으면 아무 일도 하지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ReturnDirectPartnerCommandHandler implements CommandHandler<ReturnDirectPartnerCommand, Void> {

    private final ChatRoomMemberReadRepository memberReadRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final RoomMembership roomMembership;

    @Override
    @Transactional
    public Void handle(ReturnDirectPartnerCommand command) {
        Set<UUID> partnerIds = new HashSet<>(
                memberReadRepository.findLeftDirectUserIds(command.tenantId(), command.chatRoomId())
        );
        partnerIds.remove(command.senderId());
        if (partnerIds.isEmpty()) {
            return null;
        }

        Set<UUID> participantIds = new HashSet<>(partnerIds);
        participantIds.add(command.senderId());
        roomMembership.rejoinIfLeft(
                chatRoomRepository.findByTenantIdAndId(command.tenantId(), command.chatRoomId())
                        .orElseThrow(() -> new ChatRoomNotFoundException(command.chatRoomId()))
                        .state(),
                participantIds,
                partnerIds
        );
        return null;
    }
}
