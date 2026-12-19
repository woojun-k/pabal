package com.polarishb.pabal.messenger.infrastructure.integration;

import com.polarishb.pabal.integration.contract.MessengerContract;
import com.polarishb.pabal.messenger.application.command.handler.LeaveWorkspaceChannelsCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.LeaveWorkspaceChannelsCommand;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class MessengerContractAdapter implements MessengerContract {

    private final LeaveWorkspaceChannelsCommandHandler leaveWorkspaceChannelsCommandHandler;

    @Override
    public void leaveWorkspaceChannels(UUID tenantId, UUID workspaceId, UUID userId) {
        leaveWorkspaceChannelsCommandHandler.handle(new LeaveWorkspaceChannelsCommand(tenantId, workspaceId, userId));
    }
}
