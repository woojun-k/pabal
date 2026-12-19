package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.application.command.SendableCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.port.out.observability.MessageSendMetrics;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomAccess;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.exception.DuplicateMessageException;
import com.polarishb.pabal.messenger.domain.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * 새 메시지와 답장이 함께 쓰는 전송 흐름이다. 권한 확인, 중복 처리, 지표 기록을 한 곳에서 한다.
 *
 * <p>트랜잭션을 열지 않는다.
 * 쓰기는 {@link MessageSendSupport#send}가 REQUIRES_NEW로 소유하므로, 여기서 바깥 트랜잭션을 열면
 * 전송 1건이 DB 커넥션 2개를 동시에 점유해 풀 크기만큼의 동시 전송에서 서로를 기다리게 된다.
 * 사전 조회(권한/중복)는 각자 커넥션을 반환한 뒤 send가 단독 트랜잭션으로 실행된다.
 */
@Component
@RequiredArgsConstructor
public class MessageSender {

    private final MessageSendSupport messageSendSupport;
    private final ChatRoomAccessSupport chatRoomAccessSupport;
    private final MessageSendMetrics messageSendMetrics;

    /**
     * @param newMessage 중복이 아닐 때만 호출한다
     */
    public SendMessageResult send(SendableCommand command, Supplier<Message> newMessage) {
        SendMessageResult result;
        try {
            result = sendOnce(command, newMessage);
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

        Optional<MessageState> duplicate = messageSendSupport.findDuplicate(command);
        if (duplicate.isPresent()) {
            return messageSendSupport.toDuplicateResult(duplicate.get());
        }

        try {
            return messageSendSupport.toSentResult(messageSendSupport.send(access.room(), newMessage.get()));
        } catch (DuplicateMessageException e) {
            return messageSendSupport.toDuplicateResult(messageSendSupport.loadDuplicate(command));
        }
    }
}
