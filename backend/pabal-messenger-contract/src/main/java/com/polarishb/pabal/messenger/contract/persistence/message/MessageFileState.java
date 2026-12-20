package com.polarishb.pabal.messenger.contract.persistence.message;

import java.util.UUID;

/** 파일 데이터를 뺀 정보. 메시지 목록을 읽을 때 쓴다. */
public record MessageFileState(
        UUID id,
        UUID messageId,
        String name,
        String contentType,
        long size
) {
}
