package com.polarishb.pabal.messenger.application.port.out.persistence;

import com.polarishb.pabal.messenger.contract.persistence.chatroommember.PersistedChatRoomMember;

import java.util.List;
import java.util.UUID;

public interface ChatRoomMemberWriteRepository {
    PersistedChatRoomMember append(PersistedChatRoomMember persistedMember);
    PersistedChatRoomMember update(PersistedChatRoomMember persistedMember);
    /**
     * 활성 멤버 행을 공유 잠금으로 고정한다. 트랜잭션이 끝날 때까지 탈퇴가 커밋될 수 없다.
     *
     * @return 활성 멤버가 아니면 {@code false}
     */
    boolean lockActiveMember(UUID tenantId, UUID chatRoomId, UUID userId);
    /** 멤버 행을 트랜잭션이 끝날 때까지 잠근다. 같은 멤버를 바꾸는 다른 요청은 차례를 기다린다. */
    void lockForUpdate(UUID tenantId, UUID chatRoomId, UUID userId);
    List<PersistedChatRoomMember> appendAll(List<PersistedChatRoomMember> persistedMembers);
}