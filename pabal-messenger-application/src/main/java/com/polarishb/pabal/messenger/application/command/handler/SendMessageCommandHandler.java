package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.port.out.observability.MessageSendMetrics;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.application.service.MessageSendSupport;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomAccess;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.exception.DuplicateMessageException;
import com.polarishb.pabal.messenger.domain.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class SendMessageCommandHandler implements CommandHandler<SendMessageCommand, SendMessageResult> {

    private final MessageSendSupport messageSendSupport;
    private final ChatRoomAccessSupport chatRoomAccessSupport;
    private final ClockPort clockPort;
    private final MessageSendMetrics messageSendMetrics;

    /**
     * 이 메서드는 트랜잭션을 열지 않는다.
     * 쓰기는 {@link MessageSendSupport#send}가 REQUIRES_NEW로 소유하므로, 여기서 바깥 트랜잭션을 열면
     * 전송 1건이 DB 커넥션 2개를 동시에 점유해 풀 크기만큼의 동시 전송에서 서로를 기다리게 된다.
     * 사전 조회(권한/중복)는 각자 커넥션을 반환한 뒤 send가 단독 트랜잭션으로 실행된다.
     */
    @Override
    public SendMessageResult handle(SendMessageCommand command) {
        SendMessageResult result;
        try {
            result = sendMessage(command);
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

    private SendMessageResult sendMessage(SendMessageCommand command) {
        ChatRoomAccess access = chatRoomAccessSupport.loadSendableActiveMember(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId()
        );

        // 중복 확인
        Optional<MessageState> duplicate = messageSendSupport.findDuplicate(command);
        if (duplicate.isPresent()) {
            return messageSendSupport.toDuplicateResult(duplicate.get());
        }

        // 메세지 생성 및 저장
        Message message = Message.create(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId(),
                command.clientMessageId(),
                command.content(),
                clockPort.now()
        );

        try {
            MessageState saved = messageSendSupport.send(access.room(), message);
            return messageSendSupport.toSentResult(saved);
        } catch (DuplicateMessageException e) {
            return messageSendSupport.toDuplicateResult(messageSendSupport.loadDuplicate(command));
        }
    }
}
