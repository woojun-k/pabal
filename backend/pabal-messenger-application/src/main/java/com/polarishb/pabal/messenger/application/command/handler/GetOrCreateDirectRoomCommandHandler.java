package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.command.output.GetOrCreateDirectRoomResult;
import com.polarishb.pabal.messenger.application.service.DirectRoomCreationService;
import com.polarishb.pabal.messenger.application.service.RetryingTransaction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GetOrCreateDirectRoomCommandHandler implements CommandHandler<GetOrCreateDirectRoomCommand, GetOrCreateDirectRoomResult> {

    private final DirectRoomCreationService directRoomCreationService;
    private final RetryingTransaction transaction;

    @Override
    public GetOrCreateDirectRoomResult handle(GetOrCreateDirectRoomCommand command) {
        return new GetOrCreateDirectRoomResult(transaction.execute(() -> directRoomCreationService.open(command)));
    }
}
