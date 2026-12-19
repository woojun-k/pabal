package com.polarishb.pabal.workspace.api.command.mapper;

import com.polarishb.pabal.security.authentication.PabalPrincipal;
import com.polarishb.pabal.workspace.api.command.http.request.AddWorkspaceMemberRequest;
import com.polarishb.pabal.workspace.api.command.http.request.CreateWorkspaceRequest;
import com.polarishb.pabal.workspace.api.command.http.response.AddWorkspaceMemberResponse;
import com.polarishb.pabal.workspace.api.command.http.response.CreateWorkspaceResponse;
import com.polarishb.pabal.workspace.application.command.input.AddWorkspaceMemberCommand;
import com.polarishb.pabal.workspace.application.command.input.CreateWorkspaceCommand;
import com.polarishb.pabal.workspace.application.command.input.RemoveWorkspaceMemberCommand;
import com.polarishb.pabal.workspace.application.command.output.AddWorkspaceMemberResult;
import com.polarishb.pabal.workspace.application.command.output.CreateWorkspaceResult;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class WorkspaceCommandMapper {

    public CreateWorkspaceCommand toCreateWorkspaceCommand(
            CreateWorkspaceRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new CreateWorkspaceCommand(
                principal.tenantId(),
                principal.userId(),
                request.name()
        );
    }

    public CreateWorkspaceResponse toCreateWorkspaceResponse(CreateWorkspaceResult result) {
        return new CreateWorkspaceResponse(
                result.workspaceId(),
                result.tenantId(),
                result.name(),
                result.status(),
                result.ownerId(),
                result.createdAt()
        );
    }

    public AddWorkspaceMemberCommand toAddWorkspaceMemberCommand(
            UUID workspaceId,
            AddWorkspaceMemberRequest request,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new AddWorkspaceMemberCommand(
                principal.tenantId(),
                principal.userId(),
                workspaceId,
                request.userId()
        );
    }

    public AddWorkspaceMemberResponse toAddWorkspaceMemberResponse(AddWorkspaceMemberResult result) {
        return new AddWorkspaceMemberResponse(
                result.workspaceId(),
                result.userId(),
                result.role(),
                result.joinedAt()
        );
    }

    public RemoveWorkspaceMemberCommand toRemoveWorkspaceMemberCommand(
            UUID workspaceId,
            UUID userId,
            Authentication authentication
    ) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new RemoveWorkspaceMemberCommand(principal.tenantId(), principal.userId(), workspaceId, userId);
    }
}
