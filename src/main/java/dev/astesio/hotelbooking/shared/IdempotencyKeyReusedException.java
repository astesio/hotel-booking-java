package dev.astesio.hotelbooking.shared;

/** The Idempotency-Key was already used with a different request body. */
public final class IdempotencyKeyReusedException extends DomainException {

    public IdempotencyKeyReusedException(String message) {
        super(message);
    }
}
