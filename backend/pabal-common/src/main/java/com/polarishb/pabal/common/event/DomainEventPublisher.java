package com.polarishb.pabal.common.event;

public interface DomainEventPublisher {

    /**
     * 현재 transaction 안에서 listener를 실행한다. listener가 실패하면 예외가 호출자에게 전파된다.
     */
    void publish(DomainEvent event);
}
