package com.example.inventory.exception;

import com.example.inventory.config.CorrelationIdFilter;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Central error handling: turns every exception into an <b>RFC 9457 (formerly RFC 7807) {@link ProblemDetail}</b>
 * body with {@code Content-Type: application/problem+json}.
 *
 * <p><b>Spring feature: {@code @ControllerAdvice}.</b> {@link RestControllerAdvice} is
 * {@code @ControllerAdvice} + {@code @ResponseBody}: its {@code @ExceptionHandler} methods apply to every
 * controller, so controllers contain no try/catch blocks.</p>
 *
 * <p><b>Spring feature: {@link ResponseEntityExceptionHandler}.</b> The base class already maps Spring MVC's
 * own exceptions (malformed JSON, unsupported media type, missing parameter, 405 ...) to ProblemDetail. We
 * override two of its methods to add a list of field errors for validation failures.</p>
 *
 * <p><b>Security:</b> clients never see stack traces, SQL, class names or exception messages from
 * libraries; only messages written for clients by our own exceptions. Unexpected errors are logged in full
 * on the server with the correlation id, and the client gets a generic 500 carrying the same id so the
 * two can be matched.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String TYPE_PREFIX = "urn:problem-type:";

    /**
     * One invalid field or parameter in a 400 response.
     *
     * @param field   field or parameter name, e.g. {@code price}
     * @param message what is wrong with it
     */
    public record FieldViolation(String field, String message) {
    }

    /**
     * 404 for unknown ids.
     *
     * @param ex the exception
     * @return ProblemDetail with status 404
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "not-found", "Resource not found", ex.getMessage());
    }

    /**
     * 409 for business conflicts (duplicate codes, deleting something still in use ...).
     *
     * @param ex the exception
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex) {
        return problem(HttpStatus.CONFLICT, "conflict", "Conflict", ex.getMessage());
    }

    /**
     * 422 for references to non-existent resources inside a request body.
     *
     * @param ex the exception
     * @return ProblemDetail with status 422
     */
    @ExceptionHandler(InvalidReferenceException.class)
    public ProblemDetail handleInvalidReference(InvalidReferenceException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "invalid-reference", "Invalid reference", ex.getMessage());
    }

    /**
     * 412 when {@code If-Match} does not match the current ETag.
     *
     * @param ex the exception
     * @return ProblemDetail with status 412
     */
    @ExceptionHandler(PreconditionFailedException.class)
    public ProblemDetail handlePreconditionFailed(PreconditionFailedException ex) {
        return problem(HttpStatus.PRECONDITION_FAILED, "precondition-failed", "Precondition failed", ex.getMessage());
    }

    /**
     * 409 when an issue/transfer asks for more stock than is available, or a receipt exceeds capacity.
     *
     * @param ex the exception
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(InsufficientStockException.class)
    public ProblemDetail handleInsufficientStock(InsufficientStockException ex) {
        return problem(HttpStatus.CONFLICT, "insufficient-stock", "Insufficient stock", ex.getMessage());
    }

    /**
     * 428 when an optimistic-locking operation is called without {@code If-Match}.
     *
     * @param ex the exception
     * @return ProblemDetail with status 428
     */
    @ExceptionHandler(PreconditionRequiredException.class)
    public ProblemDetail handlePreconditionRequired(PreconditionRequiredException ex) {
        return problem(HttpStatus.PRECONDITION_REQUIRED, "precondition-required", "Precondition required",
                ex.getMessage());
    }

    /**
     * 400 for semantically invalid requests (unknown sort property, malformed CSV ...).
     *
     * @param ex the exception
     * @return ProblemDetail with status 400
     */
    @ExceptionHandler(InvalidRequestException.class)
    public ProblemDetail handleInvalidRequest(InvalidRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-request", "Invalid request", ex.getMessage());
    }

    /**
     * 409 when a pessimistic lock could not be obtained within the lock timeout (another request holds the
     * stock row for too long). The client may retry.
     *
     * @param ex the exception
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ProblemDetail handlePessimisticLock(PessimisticLockingFailureException ex) {
        log.info("Pessimistic lock not acquired: {}", ex.getClass().getSimpleName());
        return problem(HttpStatus.CONFLICT, "lock-timeout", "Resource busy",
                "The stock record is being changed by another request. Retry shortly.");
    }

    /**
     * 409 when {@code @Version} optimistic locking detects a concurrent update.
     *
     * @param ex the exception (its message names internal classes, so it is not returned)
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        log.info("Optimistic locking conflict on {}", ex.getPersistentClassName());
        return problem(HttpStatus.CONFLICT, "concurrent-modification", "Concurrent modification",
                "The resource was changed by another request. Fetch it again and retry.");
    }

    /**
     * 409 when a database constraint (unique key, foreign key) rejects the change, e.g. two requests racing
     * to create the same SKU. The SQL error is logged, never returned.
     *
     * @param ex the exception
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getClass().getSimpleName());
        return problem(HttpStatus.CONFLICT, "data-integrity", "Data integrity violation",
                "The change conflicts with existing data.");
    }

    /**
     * 400 when {@code ?sort=} names a property that does not exist (Spring Data derived queries).
     *
     * @param ex the exception
     * @return ProblemDetail with status 400
     */
    @ExceptionHandler(PropertyReferenceException.class)
    public ProblemDetail handleBadSortProperty(PropertyReferenceException ex) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-sort", "Invalid sort property",
                "Cannot sort by '" + ex.getPropertyName() + "'.");
    }

    /**
     * 400 for constraint violations raised outside Spring MVC's own argument validation (e.g. by a
     * {@code @Validated} service).
     *
     * @param ex the exception
     * @return ProblemDetail with status 400 and an {@code errors} list
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        List<FieldViolation> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldViolation(lastNode(v.getPropertyPath().toString()), v.getMessage()))
                .sorted(Comparator.comparing(FieldViolation::field))
                .toList();
        return validationProblem(errors);
    }

    /**
     * 500 for anything unexpected. Full details go to the server log only.
     *
     * @param ex the exception
     * @return generic ProblemDetail with status 500
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal server error",
                "An unexpected error occurred. Quote the correlationId when reporting it.");
    }

    /**
     * 400 for {@code @Valid}/{@code @Validated @RequestBody} failures, with one entry per invalid field.
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(@NonNull MethodArgumentNotValidException ex,
                                                                  @NonNull HttpHeaders headers,
                                                                  @NonNull HttpStatusCode status,
                                                                  @NonNull WebRequest request) {
        List<FieldViolation> errors = new ArrayList<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            errors.add(new FieldViolation(fe.getField(), fe.getDefaultMessage()));
        }
        ex.getBindingResult().getGlobalErrors()
                .forEach(ge -> errors.add(new FieldViolation(ge.getObjectName(), ge.getDefaultMessage())));
        errors.sort(Comparator.comparing(FieldViolation::field).thenComparing(FieldViolation::message));
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    /**
     * 400 for constraint annotations on {@code @RequestParam}/{@code @PathVariable}/{@code @RequestHeader}
     * (Spring MVC's built-in method validation, Spring Framework 6.1+).
     */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(@NonNull HandlerMethodValidationException ex,
                                                                            @NonNull HttpHeaders headers,
                                                                            @NonNull HttpStatusCode status,
                                                                            @NonNull WebRequest request) {
        List<FieldViolation> errors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String name = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                errors.add(new FieldViolation(name, error.getDefaultMessage()));
            }
        });
        errors.sort(Comparator.comparing(FieldViolation::field));
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    /**
     * Adds the timestamp and correlation id to ProblemDetails created by the base class as well.
     */
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, @NonNull HttpHeaders headers,
                                                          @NonNull HttpStatusCode statusCode,
                                                          @NonNull WebRequest request) {
        if (body instanceof ProblemDetail pd) {
            decorate(pd);
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private ProblemDetail validationProblem(List<FieldViolation> errors) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "validation-error", "Validation failed",
                "The request contains " + errors.size() + " invalid value(s).");
        pd.setProperty("errors", errors);
        return pd;
    }

    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(TYPE_PREFIX + type));
        pd.setTitle(title);
        decorate(pd);
        return pd;
    }

    private static void decorate(ProblemDetail pd) {
        pd.setProperty("timestamp", Instant.now().toString());
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null) {
            pd.setProperty("correlationId", correlationId);
        }
    }

    private static String lastNode(String path) {
        int dot = path.lastIndexOf('.');
        return dot >= 0 ? path.substring(dot + 1) : path;
    }
}
