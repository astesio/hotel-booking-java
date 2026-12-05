package dev.astesio.hotelbooking.outbox;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    /**
     * FOR UPDATE SKIP LOCKED: with several app instances running the relay, each one takes a
     * different batch instead of waiting on (or double-publishing) the same rows.
     */
    @Query(value = """
            select * from outbox_event
             where published_at is null
             order by id
             limit :limit
               for update skip locked
            """, nativeQuery = true)
    List<OutboxEvent> lockNextBatch(@Param("limit") int limit);

    List<OutboxEvent> findByAggregateIdOrderById(String aggregateId);
}
