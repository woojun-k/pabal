package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.ReturnDirectPartnerCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageReadRepository;
import com.polarishb.pabal.messenger.application.service.RoomMembership;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 1:1 대화방에서 나간 상대를 다시 참여시킨다. 다른 방이거나 상대가 나가지 않았으면 아무 일도 하지 않는다.
 * 이미 보낸 메시지의 재요청이면 새 메시지가 없으므로 참여시키지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ReturnDirectPartnerCommandHandler implements CommandHandler<ReturnDirectPartnerCommand, Void> {

    private final ChatRoomMemberReadRepository memberReadRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final MessageReadRepository messageReadRepository;
    private final RoomMembership roomMembership;

    @Override
    @Transactional
    public Void handle(ReturnDirectPartnerCommand command) {
        memberReadRepository.findLeftDirectUserIds(command.tenantId(), command.chatRoomId()).stream()
                .filter(userId -> !userId.equals(command.senderId()))
                .findFirst()
                .ifPresent(partnerId -> returnPartner(command, partnerId));
        return null;
    }

    private void returnPartner(ReturnDirectPartnerCommand command, UUID partnerId) {
        ChatRoomState room = chatRoomRepository.findByTenantIdAndId(command.tenantId(), command.chatRoomId())
                .orElseThrow(() -> new ChatRoomNotFoundException(command.chatRoomId()))
                .state();

        // 먼저 온 같은 요청이 아직 커밋되지 않았을 수 있으므로, 잠근 뒤에 확인한다.
        roomMembership.lockDirectMembers(room, command.senderId(), partnerId);
        if (!isAlreadySent(command)) {
            roomMembership.rejoinIfLeft(room, partnerId);
        }
    }

    private boolean isAlreadySent(ReturnDirectPartnerCommand command) {
        return messageReadRepository.findByTenantIdAndChatRoomIdAndSenderIdAndClientMessageId(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId(),
                command.clientMessageId()
        ).isPresent();
    }
}
