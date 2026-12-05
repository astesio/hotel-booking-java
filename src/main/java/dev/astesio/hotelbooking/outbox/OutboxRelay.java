package dev.astesio.hotelbooking.outbox;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves events from the outbox table to the broker. Here it only logs; in production this is
 * an SQS/Kafka/RabbitMQ send. Delivery is at-least-once (a crash after sending and before the
 * commit resends the batch), so consumers must deduplicate by event id.
 */
@Component
class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH_SIZE = 50;

    private final OutboxRepository outbox;

    OutboxRelay(OutboxRepository outbox) {
        this.outbox = outbox;
    }

    @Scheduled(fixedDelayString = "${booking.outbox.relay-delay-ms}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> batch = outbox.lockNextBatch(BATCH_SIZE);
        for (OutboxEvent event : batch) {
            log.info("publish event={} type={} aggregate={} payload={}",
                    event.getId(), event.getEventType(), event.getAggregateId(), event.getPayload());
            event.markPublished(); // dirty checking turns this into an UPDATE at commit
        }
    }
}
