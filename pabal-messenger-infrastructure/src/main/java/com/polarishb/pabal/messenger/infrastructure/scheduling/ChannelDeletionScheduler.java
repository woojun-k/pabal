package com.polarishb.pabal.messenger.infrastructure.scheduling;

import com.polarishb.pabal.messenger.application.command.handler.DeleteDueRoomsCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteDueRoomsCommand;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ChannelDeletionScheduler {

    private final DeleteDueRoomsCommandHandler handler;
    private final int batchSize;

    public ChannelDeletionScheduler(
            DeleteDueRoomsCommandHandler handler,
            @Value("${pabal.messenger.channel-deletion.sweep-batch-size:100}") int batchSize
    ) {
        this.handler = handler;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${pabal.messenger.channel-deletion.sweep-delay-ms:600000}")
    public void deleteDueChannels() {
        int deletedCount = handler.handle(new DeleteDueRoomsCommand(batchSize));
        if (deletedCount > 0) {
            log.info("Deleted {} channel(s) past their scheduled deletion time", deletedCount);
        }
    }
}
