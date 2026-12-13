package com.polarishb.pabal.messenger.infrastructure.realtime.outbox;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

@Repository
@RequiredArgsConstructor
class RealtimeOutbox {

    /** 모든 instance가 공유하는 advisory lock 번호. 값 자체에는 의미가 없다. */
    private static final long DELIVERY_LOCK = 7_162_534_001L;

    private final JdbcClient jdbcClient;

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(Collection<String> destinations, String payload) {
        jdbcClient.sql("""
                        INSERT INTO realtime_outbox (destination, payload)
                        SELECT destination, :payload
                          FROM unnest(:destinations) WITH ORDINALITY AS target (destination, position)
                         ORDER BY position
                        """)
                .param("payload", payload)
                .param("destinations", destinations.toArray(String[]::new))
                .update();
    }

    /**
     * 한 번에 한 instance만 전달하게 해 저장된 순서를 지킨다. transaction이 끝나면 풀린다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Entry> lockOldest(int limit) {
        jdbcClient.sql("SELECT pg_advisory_xact_lock(:lock)")
                .param("lock", DELIVERY_LOCK)
                .query((rs, rowNum) -> 0)
                .list();
        return jdbcClient.sql("SELECT id, destination, payload FROM realtime_outbox ORDER BY id LIMIT :limit")
                .param("limit", limit)
                .query(Entry.class)
                .list();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void delete(Collection<Long> ids) {
        jdbcClient.sql("DELETE FROM realtime_outbox WHERE id = ANY(:ids)")
                .param("ids", ids.toArray(Long[]::new))
                .update();
    }

    record Entry(long id, String destination, String payload) {
    }
}
