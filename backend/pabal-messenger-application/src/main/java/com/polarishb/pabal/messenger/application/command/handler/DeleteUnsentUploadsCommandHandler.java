package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteUnsentUploadsCommand;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageFileRepository;
import com.polarishb.pabal.messenger.application.port.out.persistence.MessageImageRepository;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** 올리기만 하고 보내지 않은 이미지와 파일을 지운다. 지운 개수를 돌려준다. */
@Component
@RequiredArgsConstructor
public class DeleteUnsentUploadsCommandHandler implements CommandHandler<DeleteUnsentUploadsCommand, Integer> {

    private final MessageImageRepository messageImageRepository;
    private final MessageFileRepository messageFileRepository;
    private final ClockPort clockPort;

    @Override
    public Integer handle(DeleteUnsentUploadsCommand command) {
        Instant createdBefore = clockPort.now().minus(command.minimumAge());
        return messageImageRepository.deleteUnsentBefore(createdBefore)
                + messageFileRepository.deleteUnsentBefore(createdBefore);
    }
}
