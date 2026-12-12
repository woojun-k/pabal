package com.polarishb.pabal.messenger.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.messenger.application.command.input.SendReplyCommand;
import com.polarishb.pabal.messenger.application.command.output.SendMessageResult;
import com.polarishb.pabal.messenger.application.port.out.time.ClockPort;
import com.polarishb.pabal.messenger.application.service.ChatRoomAccessSupport;
import com.polarishb.pabal.messenger.application.service.context.ChatRoomAccess;
import com.polarishb.pabal.messenger.application.service.MessageSendSupport;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import com.polarishb.pabal.messenger.domain.exception.DuplicateMessageException;
import com.polarishb.pabal.messenger.domain.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class SendReplyCommandHandler implements CommandHandler<SendReplyCommand, SendMessageResult> {

    private final MessageSendSupport messageSendSupport;
    private final ChatRoomAccessSupport chatRoomAccessSupport;
    private final ClockPort clockPort;

    /**
     * 이 메서드는 트랜잭션을 열지 않는다.
     * 쓰기는 {@link MessageSendSupport#send}가 REQUIRES_NEW로 소유하므로, 여기서 바깥 트랜잭션을 열면
     * 전송 1건이 DB 커넥션 2개를 동시에 점유해 풀 크기만큼의 동시 전송에서 서로를 기다리게 된다.
     * 사전 조회(권한/중복)는 각자 커넥션을 반환한 뒤 send가 단독 트랜잭션으로 실행된다.
     */
    @Override
    public SendMessageResult handle(SendReplyCommand command) {

        ChatRoomAccess access = chatRoomAccessSupport.loadSendableActiveMember(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId()
        );

        // 답글 로드
        MessageState replyTarget = messageSendSupport.loadReplyTarget(
                command.tenantId(),
                command.replyToMessageId()
        );

        // 답글 검증
        messageSendSupport.validateReplyTarget(
                replyTarget,
                command.chatRoomId()
        );

        // 중복 검증
        Optional<MessageState> duplicate = messageSendSupport.findDuplicate(command);
        if (duplicate.isPresent()) {
            return messageSendSupport.toDuplicateResult(duplicate.get());
        }

        // 메세지 생성 및 저장
        Message message = Message.createReply(
                command.tenantId(),
                command.chatRoomId(),
                command.senderId(),
                command.clientMessageId(),
                command.replyToMessageId(),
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
