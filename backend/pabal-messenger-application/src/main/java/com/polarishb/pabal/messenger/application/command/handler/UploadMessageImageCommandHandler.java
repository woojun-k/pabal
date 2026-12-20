package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.UploadMessageImageCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageImageRepository;
import com.polarishb.pabal.messenger.application.port.out.identity.RoomParticipantDirectoryPort;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.domain.exception.MemberNotActiveException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** 올린 이미지의 ID를 돌려준다. 어느 방에 보낼지는 메시지를 보낼 때 정한다. */
@Component
@RequiredArgsConstructor
public class UploadMessageImageCommandHandler implements CommandHandler<UploadMessageImageCommand, UUID> {

    private final MessageImageRepository messageImageRepository;
    private final RoomParticipantDirectoryPort participantDirectoryPort;
    private final ClockPort clockPort;

    @Override
    public UUID handle(UploadMessageImageCommand command) {
        if (!participantDirectoryPort.existsActiveTenantMember(command.tenantId(), command.uploaderId())) {
            throw new MemberNotActiveException(command.uploaderId());
        }
        return messageImageRepository.save(
                command.tenantId(), command.uploaderId(), command.image(), clockPort.now()
        );
    }
}
