package com.polarishb.pabal.messenger.api.command.mapper;

import com.polarishb.pabal.messenger.api.command.http.request.*;
import com.polarishb.pabal.messenger.api.command.http.response.*;
import com.polarishb.pabal.messenger.application.command.input.*;
import com.polarishb.pabal.messenger.application.command.output.*;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class RoomCommandMapper {

    public JoinRoomCommand toJoinRoomCommand(
            UUID chatRoomId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new JoinRoomCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId()
        );
    }

    public LeaveRoomCommand toLeaveRoomCommand(
            UUID chatRoomId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new LeaveRoomCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId()
        );
    }

    public CreateGroupRoomCommand toCreateGroupRoomCommand(
            CreateGroupRoomRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new CreateGroupRoomCommand(
                principal.tenantId(),
                principal.userId(),
                request.participantIds(),
                request.roomName()
        );
    }

    public CreateChannelRoomCommand toCreateChannelRoomCommand(
            CreateChannelRoomRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new CreateChannelRoomCommand(
                principal.tenantId(),
                principal.userId(),
                request.workspaceId(),
                request.channelName(),
                request.isPrivate(),
                request.description(),
                request.participantIds() != null ? request.participantIds() : List.of()
        );
    }

    public ScheduleRoomDeletionCommand toScheduleRoomDeletionCommand(
            UUID chatRoomId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new ScheduleRoomDeletionCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId()
        );
    }

    public DeleteRoomImmediatelyCommand toDeleteRoomImmediatelyCommand(
            UUID chatRoomId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new DeleteRoomImmediatelyCommand(
                principal.tenantId(),
                chatRoomId,
                principal.userId()
        );
    }

    public CreateRoomResponse toCreateRoomResponse(CreateRoomResult result) {
        return new CreateRoomResponse(
                result.chatRoomId(),
                result.roomName()
        );
    }
}
