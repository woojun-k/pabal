package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.command.SendableCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.port.out.observability.MessageSendMetrics;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomAccess;
import com.polarishb.pabal.messenger.domain.exception.DuplicateMessageException;
import com.polarishb.pabal.messenger.domain.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * 새 메시지와 답장이 함께 쓰는 전송 흐름이다. 권한 확인, 중복 처리, 지표 기록을 한 곳에서 한다.
 */
@Component
@RequiredArgsConstructor
public class MessageSender {

    private final MessageSendSupport messageSendSupport;
    private final ChatRoomAccessSupport chatRoomAccessSupport;
    private final MessageSendMetrics messageSendMetrics;
    private final RetryingTransaction transaction;

    /**
     * @param newMessage 중복이 아닐 때만 호출한다
     */
    public SendMessageResult send(SendableCommand command, Supplier<Message> newMessage) {
        SendMessageResult result;
        try {
            result = transaction.execute(() -> sendOnce(command, newMessage));
        } catch (DuplicateMessageException ex) {
            // transaction을 연 쪽이 다시 실행하므로 아직 실패가 아니다.
            throw ex;
        } catch (RuntimeException ex) {
            messageSendMetrics.recordFailed();
            throw ex;
        }

        if (result.isDuplicated()) {
            messageSendMetrics.recordDuplicate();
        } else {
            messageSendMetrics.recordSent();
        }
        return result;
    }

    private SendMessageResult sendOnce(SendableCommand command, Supplier<Message> newMessage) {
        ChatRoomAccess access = chatRoomAccessSupport.loadSendableActiveMember(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId()
        );

        return messageSendSupport.findDuplicate(command)
                .map(messageSendSupport::toDuplicateResult)
                .orElseGet(() -> messageSendSupport.toSentResult(
                        messageSendSupport.send(access.room(), newMessage.get(), command.fileIds())
                ));
    }
}
