package dev.astesio.hotelbooking.shared;

/** Check-in/check-out dates are not a valid stay. */
public final class InvalidStayException extends DomainException {

    public InvalidStayException(String message) {
        super(message);
    }
}
