package com.polarishb.pabal.messenger.infrastructure.scheduling;

import com.polarishb.pabal.messenger.application.command.handler.DeleteUnsentUploadsCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteUnsentUploadsCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class UnsentUploadScheduler {

    private static final Duration MINIMUM_AGE = Duration.ofDays(1);

    private final DeleteUnsentUploadsCommandHandler handler;

    @Scheduled(fixedDelayString = "${pabal.messenger.unsent-upload.sweep-delay-ms:3600000}")
    public void deleteUnsentUploads() {
        int deletedCount = handler.handle(new DeleteUnsentUploadsCommand(MINIMUM_AGE));
        if (deletedCount > 0) {
            log.info("Deleted uploads that were never sent: deleted={}", deletedCount);
        }
    }
}
