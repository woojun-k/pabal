package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.authorization.MessengerPermission;
import com.polarishb.pabal.messenger.application.authorization.PermissionCheck;
import com.polarishb.pabal.messenger.application.port.out.authorization.PermissionPort;
import com.polarishb.pabal.messenger.domain.exception.ChannelPermissionDeniedException;
import com.polarishb.pabal.messenger.domain.exception.RoomInvitePermissionDeniedException;
import com.polarishb.pabal.messenger.domain.exception.UnauthorizedRoomDeletionException;
import com.polarishb.pabal.messenger.domain.model.ChatRoom;
import com.polarishb.pabal.messenger.domain.model.vo.ChannelSettings;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ChatRoomAuthorizationService {

    private final PermissionPort permissionPort;

    public void requireChannelCreation(UUID tenantId, UUID requesterId, UUID workspaceId) {
        requireChannelPermission(tenantId, requesterId, workspaceId, MessengerPermission.CHANNEL_CREATE);
    }

    public void requireChannelInvite(UUID tenantId, UUID requesterId, UUID workspaceId) {
        requireChannelPermission(tenantId, requesterId, workspaceId, MessengerPermission.CHANNEL_INVITE);
    }

    public void requireRoomInvite(UUID tenantId, UUID requesterId) {
        PermissionCheck check = PermissionCheck.tenant(
                tenantId,
                requesterId,
                MessengerPermission.ROOM_INVITE
        );

        if (!permissionPort.hasPermission(check)) {
            throw new RoomInvitePermissionDeniedException(
                    requesterId,
                    MessengerPermission.ROOM_INVITE.value()
            );
        }
    }

    public void validateCanScheduleRoomDeletion(ChatRoom room, UUID requesterId) {
        validateCanDeleteRoom(
                room,
                requesterId,
                MessengerPermission.CHANNEL_DELETE_SCHEDULE_OWN,
                MessengerPermission.CHANNEL_DELETE_SCHEDULE_ANY
        );
    }

    public void validateCanImmediatelyDeleteRoom(ChatRoom room, UUID requesterId) {
        validateCanDeleteRoom(
                room,
                requesterId,
                MessengerPermission.CHANNEL_DELETE_EXECUTE_OWN,
                MessengerPermission.CHANNEL_DELETE_EXECUTE_ANY
        );
    }

    private void requireChannelPermission(
            UUID tenantId,
            UUID requesterId,
            UUID workspaceId,
            MessengerPermission permission
    ) {
        if (!permissionPort.hasPermission(PermissionCheck.workspace(tenantId, requesterId, workspaceId, permission))) {
            throw new ChannelPermissionDeniedException(requesterId, workspaceId, null, permission.value());
        }
    }

    private void validateCanDeleteRoom(
            ChatRoom room,
            UUID requesterId,
            MessengerPermission ownPermission,
            MessengerPermission anyPermission
    ) {
        boolean creator = room.getCreatedBy().equals(requesterId);
        if (creator && hasRoomPermission(room, requesterId, ownPermission)) {
            return;
        }
        if (hasRoomPermission(room, requesterId, anyPermission)) {
            return;
        }

        MessengerPermission requiredPermission = creator ? ownPermission : anyPermission;
        throw new UnauthorizedRoomDeletionException(requesterId, room.getId(), requiredPermission.value());
    }

    private boolean hasRoomPermission(ChatRoom room, UUID requesterId, MessengerPermission permission) {
        return permissionPort.hasPermission(PermissionCheck.room(
                room.getTenantId(),
                requesterId,
                workspaceIdOf(room),
                room.getId(),
                permission
        ));
    }

    private UUID workspaceIdOf(ChatRoom room) {
        ChannelSettings settings = room.getChannelSettings();
        return settings == null ? null : settings.workspaceId();
    }
}
