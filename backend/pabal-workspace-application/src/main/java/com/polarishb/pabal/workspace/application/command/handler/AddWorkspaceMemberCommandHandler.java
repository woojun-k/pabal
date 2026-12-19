package com.polarishb.pabal.workspace.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.common.exception.InvalidInputException;
import com.polarishb.pabal.integration.contract.UserContract;
import com.polarishb.pabal.workspace.application.authorization.WorkspacePermission;
import com.polarishb.pabal.workspace.application.command.input.AddWorkspaceMemberCommand;
import com.polarishb.pabal.workspace.application.command.output.AddWorkspaceMemberResult;
import com.polarishb.pabal.workspace.application.port.out.persistence.WorkspaceMemberRepository;
import com.polarishb.pabal.workspace.application.port.out.persistence.WorkspaceRepository;
import com.polarishb.pabal.workspace.application.port.out.time.ClockPort;
import com.polarishb.pabal.workspace.application.service.WorkspaceAuthorizationService;
import com.polarishb.pabal.workspace.contract.persistence.PersistedWorkspaceMember;
import com.polarishb.pabal.workspace.contract.persistence.WorkspaceMemberPersistenceMapper;
import com.polarishb.pabal.workspace.domain.exception.WorkspaceNotFoundException;
import com.polarishb.pabal.workspace.domain.model.WorkspaceMember;
import com.polarishb.pabal.workspace.domain.model.type.WorkspaceRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class AddWorkspaceMemberCommandHandler
        implements CommandHandler<AddWorkspaceMemberCommand, AddWorkspaceMemberResult> {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final UserContract userContract;
    private final ClockPort clockPort;

    @Override
    @Transactional
    public AddWorkspaceMemberResult handle(AddWorkspaceMemberCommand command) {
        // 같은 사용자를 동시에 추가해도 unique 제약에 걸리지 않도록 workspace 단위로 차례를 정한다.
        if (!workspaceRepository.lockActive(command.tenantId(), command.workspaceId())) {
            throw new WorkspaceNotFoundException(command.workspaceId());
        }
        authorizationService.require(
                command.tenantId(),
                command.requesterId(),
                command.workspaceId(),
                WorkspacePermission.WORKSPACE_MEMBER_INVITE
        );
        if (!userContract.existsUserInTenant(command.userId(), command.tenantId())) {
            throw new InvalidInputException("workspace 멤버는 활성 tenant user여야 합니다");
        }

        Instant now = clockPort.now();
        PersistedWorkspaceMember saved = workspaceMemberRepository
                .findByTenantIdAndWorkspaceIdAndUserId(command.tenantId(), command.workspaceId(), command.userId())
                .map(existing -> workspaceMemberRepository.update(
                        existing.withMember(existing.member().rejoin(WorkspaceRole.MEMBER, now))
                ))
                .orElseGet(() -> workspaceMemberRepository.append(
                        WorkspaceMemberPersistenceMapper.toDraft(WorkspaceMember.join(
                                command.tenantId(),
                                command.workspaceId(),
                                command.userId(),
                                WorkspaceRole.MEMBER,
                                now
                        ))
                ));

        return new AddWorkspaceMemberResult(
                saved.state().workspaceId(),
                saved.state().userId(),
                saved.state().role().name(),
                saved.state().joinedAt()
        );
    }
}
