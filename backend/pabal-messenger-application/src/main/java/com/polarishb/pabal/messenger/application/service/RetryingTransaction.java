package com.polarishb.pabal.messenger.application.service;

import com.polarishb.pabal.messenger.domain.exception.DuplicateDirectChatMappingException;
import com.polarishb.pabal.messenger.domain.exception.DuplicateMessageException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.function.Supplier;

/**
 * 작업을 transaction 하나로 실행한다. 동시에 온 요청이 같은 방이나 메시지를 먼저 저장했으면,
 * 그 결과가 보이는 새 transaction에서 한 번 더 실행한다.
 *
 * <p>이미 열린 transaction 안에서 부르면 참여만 한다. 실패한 transaction은 이어서 쓸 수 없으므로 연 쪽이 다시 실행한다.
 */
@Component
@RequiredArgsConstructor
public class RetryingTransaction {

    private final TransactionOperations transactions;

    public <T> T execute(Supplier<T> work) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return work.get();
        }
        try {
            return transactions.execute(status -> work.get());
        } catch (DuplicateDirectChatMappingException | DuplicateMessageException ex) {
            return transactions.execute(status -> work.get());
        }
    }
}
