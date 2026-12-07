package dev.astesio.hotelbooking.shared;

import java.util.stream.Stream;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every error leaves as RFC 9457 "problem+json". The parent class already maps Spring MVC's own
 * errors (missing header, bad JSON, constraint violations on parameters) to ProblemDetail.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  @ExceptionHandler(DomainException.class)
  ProblemDetail handleDomain(DomainException ex) {
    // Pattern matching over a sealed hierarchy: exhaustive, no "default" branch needed.
    HttpStatus status = switch (ex) {
      case NotFoundException e -> HttpStatus.NOT_FOUND;
      case NoAvailabilityException e -> HttpStatus.CONFLICT;
      case InvalidStatusTransitionException e -> HttpStatus.CONFLICT;
      case IdempotencyKeyReusedException e -> HttpStatus.UNPROCESSABLE_ENTITY;
      case InvalidStayException e -> HttpStatus.BAD_REQUEST;
    };
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
    problem.setTitle(ex.getClass().getSimpleName().replace("Exception", ""));
    return problem;
  }

  /** Two requests changed the same booking at the same time; @Version let only the first win. */
  @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
  ProblemDetail handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
        "The booking was changed by another request. Reload it and try again.");
    problem.setTitle("ConcurrentModification");
    return problem;
  }

  /** Deadlock or lock timeout. Nothing was saved, so the client can send the same request again. */
  @ExceptionHandler(PessimisticLockingFailureException.class)
  ProblemDetail handleLockFailure(PessimisticLockingFailureException ex) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
        "The request could not get a database lock. Try again.");
    problem.setTitle("LockFailure");
    return problem;
  }

  /** @Valid on a body alone: Spring throws MethodArgumentNotValidException. */
  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
      HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    return validationFailed(ex.getBindingResult().getFieldErrors().stream()
        .map(field -> field.getField() + ": " + field.getDefaultMessage()));
  }

  /**
   * Spring 6.1+: when a handler also has constraints on simple parameters (here @NotBlank on the
   * Idempotency-Key header), the whole method is validated at once and this exception is thrown
   * instead, with the body errors inside it.
   */
  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
      HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    return validationFailed(ex.getParameterValidationResults().stream()
        .flatMap(result -> result instanceof ParameterErrors body
            ? body.getFieldErrors().stream().map(f -> f.getField() + ": " + f.getDefaultMessage())
            : result.getResolvableErrors().stream().map(e ->
                result.getMethodParameter().getParameterName() + ": " + e.getDefaultMessage())));
  }

  private static ResponseEntity<Object> validationFailed(Stream<String> errors) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request.");
    problem.setTitle("ValidationFailed");
    problem.setProperty("errors", errors.sorted().toList());
    return ResponseEntity.badRequest().body(problem);
  }
}
