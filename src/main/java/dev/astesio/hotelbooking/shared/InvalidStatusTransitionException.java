package dev.astesio.hotelbooking.shared;

/** The booking cannot move to the requested status. */
public final class InvalidStatusTransitionException extends DomainException {

    public InvalidStatusTransitionException(String message) {
        super(message);
    }
}
