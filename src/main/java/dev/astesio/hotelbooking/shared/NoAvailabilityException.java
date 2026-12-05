package dev.astesio.hotelbooking.shared;

/** At least one night of the stay is sold out. */
public final class NoAvailabilityException extends DomainException {

    public NoAvailabilityException(String message) {
        super(message);
    }
}
