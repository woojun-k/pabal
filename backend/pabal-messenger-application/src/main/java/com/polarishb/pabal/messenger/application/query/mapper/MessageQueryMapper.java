package com.polarishb.pabal.messenger.application.query.mapper;

import com.polarishb.pabal.messenger.application.query.output.MessageFileDto;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageFileState;
import com.polarishb.pabal.messenger.application.query.output.MessageDto;
import com.polarishb.pabal.messenger.application.query.output.MessageReactionDto;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageReactionState;
import com.polarishb.pabal.messenger.contract.persistence.message.MessageState;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class MessageQueryMapper {

    public MessageDto toMessageDto(
            MessageState message,
            List<MessageReactionState> reactions,
            List<MessageFileState> files
    ) {
        return new MessageDto(
                message.id(),
                message.chatRoomId(),
                message.senderId(),
                message.clientMessageId(),
                message.sequence(),
                message.content(),
                message.status().name(),
                message.replyToMessageId(),
                message.createdAt(),
                message.updatedAt(),
                message.deletedAt(),
                toReactionDtos(message.id(), reactions),
                files.stream()
                        .filter(file -> file.messageId().equals(message.id()))
                        .map(file -> new MessageFileDto(
                                file.id(), file.name(), file.contentType(), file.size()
                        ))
                        .toList()
        );
    }

    public List<MessageDto> toMessageDtosOldestFirst(
            List<MessageState> messagesDesc,
            List<MessageReactionState> reactions,
            List<MessageFileState> files
    ) {
        List<MessageDto> result = messagesDesc.stream()
                .map(message -> toMessageDto(message, reactions, files))
                .collect(Collectors.toCollection(ArrayList::new));

        Collections.reverse(result);
        return result;
    }

    private List<MessageReactionDto> toReactionDtos(UUID messageId, List<MessageReactionState> reactions) {
        return reactions.stream()
                .filter(reaction -> reaction.messageId().equals(messageId))
                .collect(Collectors.groupingBy(
                        MessageReactionState::emoji,
                        LinkedHashMap::new,
                        Collectors.mapping(MessageReactionState::userId, Collectors.toList())
                ))
                .entrySet().stream()
                .map(reaction -> new MessageReactionDto(reaction.getKey(), reaction.getValue()))
                .toList();
    }
}
