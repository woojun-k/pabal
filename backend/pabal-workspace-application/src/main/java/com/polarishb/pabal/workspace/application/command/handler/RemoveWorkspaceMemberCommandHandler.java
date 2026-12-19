package com.polarishb.pabal.workspace.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.integration.contract.MessengerContract;
import com.polarishb.pabal.workspace.application.authorization.WorkspacePermission;
import com.polarishb.pabal.workspace.application.command.input.RemoveWorkspaceMemberCommand;
import com.polarishb.pabal.workspace.application.port.out.authorization.UserAuthorizationRevocationPort;
import com.polarishb.pabal.workspace.application.port.out.persistence.WorkspaceMemberRepository;
import com.polarishb.pabal.workspace.application.port.out.persistence.WorkspaceRepository;
import com.polarishb.pabal.workspace.application.port.out.time.ClockPort;
import com.polarishb.pabal.workspace.application.service.WorkspaceAuthorizationService;
import com.polarishb.pabal.workspace.contract.persistence.PersistedWorkspaceMember;
import com.polarishb.pabal.workspace.domain.exception.WorkspaceMemberNotFoundException;
import com.polarishb.pabal.workspace.domain.exception.WorkspaceNotFoundException;
import com.polarishb.pabal.workspace.domain.model.WorkspaceMember;
import com.polarishb.pabal.workspace.domain.model.type.WorkspaceRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RemoveWorkspaceMemberCommandHandler implements CommandHandler<RemoveWorkspaceMemberCommand, Void> {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final UserAuthorizationRevocationPort authorizationRevocationPort;
    private final MessengerContract messengerContract;
    private final ClockPort clockPort;

    @Override
    @Transactional
    public Void handle(RemoveWorkspaceMemberCommand command) {
        // 두 OWNER가 동시에 서로를 내보내 OWNER가 없어지지 않도록 workspace 단위로 차례를 정한다.
        if (!workspaceRepository.lockActive(command.tenantId(), command.workspaceId())) {
            throw new WorkspaceNotFoundException(command.workspaceId());
        }
        requirePermission(command, WorkspacePermission.WORKSPACE_MEMBER_REMOVE);

        PersistedWorkspaceMember persisted = workspaceMemberRepository
                .findByTenantIdAndWorkspaceIdAndUserId(command.tenantId(), command.workspaceId(), command.userId())
                .filter(candidate -> candidate.member().isActive())
                .orElseThrow(() -> new WorkspaceMemberNotFoundException(command.workspaceId(), command.userId()));
        WorkspaceMember member = persisted.member();
        if (member.getRole() != WorkspaceRole.MEMBER) {
            requirePermission(command, WorkspacePermission.WORKSPACE_MEMBER_ADMIN_REMOVE);
        }

        boolean hasAnotherActiveOwner = workspaceMemberRepository.existsAnotherActiveOwner(
                command.tenantId(),
                command.workspaceId(),
                command.userId()
        );
        workspaceMemberRepository.update(
                persisted.withMember(member.leave(clockPort.now(), hasAnotherActiveOwner))
        );
        messengerContract.leaveWorkspaceChannels(command.tenantId(), command.workspaceId(), command.userId());
        authorizationRevocationPort.revoke(command.tenantId(), command.userId());
        return null;
    }

    private void requirePermission(RemoveWorkspaceMemberCommand command, WorkspacePermission permission) {
        authorizationService.require(
                command.tenantId(),
                command.requesterId(),
                command.workspaceId(),
                permission
        );
    }
}
