package com.polarishb.pabal.messenger.application.service.context;

import java.util.UUID;

/**
 * @param name 방 이름이 없고 멤버 이름도 찾지 못하면 null
 * @param directPartnerId 이름 없는 1:1 대화방이 아니면 null
 */
public record RoomDisplayIdentity(
    String name,
    UUID directPartnerId
) {}
