package dev.astesio.hotelbooking.shared;

/** Resource does not exist. */
public final class NotFoundException extends DomainException {

    public NotFoundException(String message) {
        super(message);
    }
}
