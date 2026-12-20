package com.polarishb.pabal.messenger.api.command.http;

import com.polarishb.pabal.messenger.api.command.http.request.*;
import com.polarishb.pabal.messenger.api.command.http.response.*;
import com.polarishb.pabal.messenger.api.command.mapper.RoomCommandMapper;
import com.polarishb.pabal.messenger.application.command.handler.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class RoomCommandController {

    private final RoomCommandMapper roomCommandMapper;
    private final JoinRoomCommandHandler joinRoomCommandHandler;
    private final LeaveRoomCommandHandler leaveRoomCommandHandler;
    private final CreateGroupRoomCommandHandler createGroupRoomCommandHandler;
    private final CreateChannelRoomCommandHandler createChannelRoomCommandHandler;
    private final ScheduleRoomDeletionCommandHandler scheduleRoomDeletionCommandHandler;
    private final DeleteRoomImmediatelyCommandHandler deleteRoomImmediatelyCommandHandler;

    @PutMapping("/chat-rooms/{chatRoomId}/members/me")
    public ResponseEntity<Void> joinRoom(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        joinRoomCommandHandler.handle(
                roomCommandMapper.toJoinRoomCommand(chatRoomId, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/chat-rooms/{chatRoomId}/members/me")
    public ResponseEntity<Void> leaveRoom(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        leaveRoomCommandHandler.handle(
                roomCommandMapper.toLeaveRoomCommand(chatRoomId, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/chat-rooms/groups")
    public CreateRoomResponse createGroupRoom(
            @Valid @RequestBody CreateGroupRoomRequest request,
            Authentication authentication
    ) {
        return roomCommandMapper.toCreateRoomResponse(
                createGroupRoomCommandHandler.handle(
                        roomCommandMapper.toCreateGroupRoomCommand(request, authentication)
                )
        );
    }

    @PostMapping("/chat-rooms/channels")
    public CreateRoomResponse createChannelRoom(
            @Valid @RequestBody CreateChannelRoomRequest request,
            Authentication authentication
    ) {
        return roomCommandMapper.toCreateRoomResponse(
                createChannelRoomCommandHandler.handle(
                        roomCommandMapper.toCreateChannelRoomCommand(request, authentication)
                )
        );
    }

    @PutMapping("/chat-rooms/{chatRoomId}/deletion-schedule")
    public ResponseEntity<Void> scheduleRoomDeletion(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        scheduleRoomDeletionCommandHandler.handle(
                roomCommandMapper.toScheduleRoomDeletionCommand(chatRoomId, authentication)
        );
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/chat-rooms/{chatRoomId}")
    public ResponseEntity<Void> deleteRoomImmediately(
            @PathVariable UUID chatRoomId,
            Authentication authentication
    ) {
        deleteRoomImmediatelyCommandHandler.handle(
                roomCommandMapper.toDeleteRoomImmediatelyCommand(chatRoomId, authentication)
        );
        return ResponseEntity.noContent().build();
    }
}
