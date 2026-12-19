package com.polarishb.pabal.workspace.api.command.http;

import com.polarishb.pabal.workspace.api.command.http.request.AddWorkspaceMemberRequest;
import com.polarishb.pabal.workspace.api.command.http.request.CreateWorkspaceRequest;
import com.polarishb.pabal.workspace.api.command.http.response.AddWorkspaceMemberResponse;
import com.polarishb.pabal.workspace.api.command.http.response.CreateWorkspaceResponse;
import com.polarishb.pabal.workspace.api.command.mapper.WorkspaceCommandMapper;
import com.polarishb.pabal.workspace.application.command.handler.AddWorkspaceMemberCommandHandler;
import com.polarishb.pabal.workspace.application.command.handler.CreateWorkspaceCommandHandler;
import com.polarishb.pabal.workspace.application.command.handler.RemoveWorkspaceMemberCommandHandler;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class WorkspaceCommandController {

    private final WorkspaceCommandMapper workspaceCommandMapper;
    private final CreateWorkspaceCommandHandler createWorkspaceCommandHandler;
    private final AddWorkspaceMemberCommandHandler addWorkspaceMemberCommandHandler;
    private final RemoveWorkspaceMemberCommandHandler removeWorkspaceMemberCommandHandler;

    @PostMapping("/workspaces")
    public CreateWorkspaceResponse createWorkspace(
            @Valid @RequestBody CreateWorkspaceRequest request,
            Authentication authentication
    ) {
        return workspaceCommandMapper.toCreateWorkspaceResponse(
                createWorkspaceCommandHandler.handle(
                        workspaceCommandMapper.toCreateWorkspaceCommand(request, authentication)
                )
        );
    }

    @PostMapping("/workspaces/{workspaceId}/members")
    public AddWorkspaceMemberResponse addMember(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody AddWorkspaceMemberRequest request,
            Authentication authentication
    ) {
        return workspaceCommandMapper.toAddWorkspaceMemberResponse(
                addWorkspaceMemberCommandHandler.handle(
                        workspaceCommandMapper.toAddWorkspaceMemberCommand(workspaceId, request, authentication)
                )
        );
    }

    @DeleteMapping("/workspaces/{workspaceId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(
            @PathVariable UUID workspaceId,
            @PathVariable UUID userId,
            Authentication authentication
    ) {
        removeWorkspaceMemberCommandHandler.handle(
                workspaceCommandMapper.toRemoveWorkspaceMemberCommand(workspaceId, userId, authentication)
        );
    }
}
