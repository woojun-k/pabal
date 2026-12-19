package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.LeaveWorkspaceChannelsCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomMemberReadRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.ChatRoomReadRepository;
import com.polarishb.pabal.messenger.application.service.RoomMembership;
import com.polarishb.pabal.messenger.contract.persistence.chatroom.ChatRoomState;
import com.polarishb.pabal.messenger.domain.exception.ChatRoomNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * workspace에서 나간 사용자를 그 workspace의 채널에서 내보낸다.
 * 참여 기록을 남겨 두면 다시 workspace에 들어왔을 때 비공개 채널까지 다시 열린다.
 */
@Component
@RequiredArgsConstructor
public class LeaveWorkspaceChannelsCommandHandler implements CommandHandler<LeaveWorkspaceChannelsCommand, Void> {

    private final ChatRoomMemberReadRepository chatRoomMemberReadRepository;
    private final ChatRoomReadRepository chatRoomReadRepository;
    private final RoomMembership roomMembership;

    @Override
    @Transactional
    public Void handle(LeaveWorkspaceChannelsCommand command) {
        chatRoomMemberReadRepository
                .findActiveChannelIds(command.tenantId(), command.workspaceId(), command.userId())
                .forEach(chatRoomId -> leave(command, chatRoomId));
        return null;
    }

    private void leave(LeaveWorkspaceChannelsCommand command, UUID chatRoomId) {
        ChatRoomState room = chatRoomReadRepository.findByTenantIdAndId(command.tenantId(), chatRoomId)
                .orElseThrow(() -> new ChatRoomNotFoundException(chatRoomId));
        roomMembership.leaveIfActive(room, command.userId());
    }
}
