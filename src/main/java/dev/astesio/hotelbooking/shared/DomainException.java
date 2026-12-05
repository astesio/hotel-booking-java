package dev.astesio.hotelbooking.shared;

/**
 * Business errors. "sealed" lists every subtype, so the exception handler's switch is checked
 * by the compiler: add a new error and forget its HTTP status, and the build fails.
 */
public abstract sealed class DomainException extends RuntimeException
        permits NotFoundException, NoAvailabilityException, InvalidStatusTransitionException,
                IdempotencyKeyReusedException, InvalidStayException {

    protected DomainException(String message) {
        super(message);
    }
}
