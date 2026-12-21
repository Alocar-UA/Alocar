package pt.ua.tqs.alocar.adapters.web;

import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import pt.ua.tqs.alocar.application.ActivationLinkInvalidException;
import pt.ua.tqs.alocar.application.BusinessRuleException;
import pt.ua.tqs.alocar.application.FleetService;
import pt.ua.tqs.alocar.application.InvalidCredentialsException;
import pt.ua.tqs.alocar.application.InvalidPasswordException;
import pt.ua.tqs.alocar.application.JoinLinkDisabledException;
import pt.ua.tqs.alocar.application.NotFoundException;
import pt.ua.tqs.alocar.application.PaymentDeclinedException;
import pt.ua.tqs.alocar.domain.InvalidOpeningHoursException;
import pt.ua.tqs.alocar.domain.InvalidPeriodException;

/** Maps application errors to RFC 9457 problem details; refused rules carry the rule ID. */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    /** US09: an opening schedule the domain refuses, such as hours outside the 15-minute blocks. */
    @ExceptionHandler(InvalidOpeningHoursException.class)
    ProblemDetail invalidOpeningHours(InvalidOpeningHoursException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** BR12: a password the policy refuses. */
    @ExceptionHandler(InvalidPasswordException.class)
    ProblemDetail invalidPassword(InvalidPasswordException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** BR12: failed login; the same answer whatever the reason (OWASP). */
    @ExceptionHandler(InvalidCredentialsException.class)
    ProblemDetail invalidCredentials(InvalidCredentialsException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    /** US15: a period of indicators that ends before it starts. */
    @ExceptionHandler(InvalidPeriodException.class)
    ProblemDetail invalidPeriod(InvalidPeriodException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** A request body that breaks its bean validation constraints; the detail lists their messages. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidRequest(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .sorted()
                .collect(Collectors.joining("; "));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    @ExceptionHandler(BusinessRuleException.class)
    ProblemDetail ruleViolated(BusinessRuleException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("rule", e.getRule());
        return problem;
    }

    /** BR12: an activation link that is unknown, used or expired; the same answer for all three. */
    @ExceptionHandler(ActivationLinkInvalidException.class)
    ProblemDetail activationLinkInvalid(ActivationLinkInvalidException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.GONE, e.getMessage());
    }

    /** UC1: the join link existed but was disabled. */
    @ExceptionHandler(JoinLinkDisabledException.class)
    ProblemDetail joinLinkDisabled(JoinLinkDisabledException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.GONE, e.getMessage());
    }

    @ExceptionHandler(PaymentDeclinedException.class)
    ProblemDetail paymentDeclined(PaymentDeclinedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.PAYMENT_REQUIRED, e.getMessage());
    }

    /** Two residents tried to pick up the same scooter at the same time; the second one loses. */
    /**
     * The scooter changed after this request read it: returned, sent to maintenance, recovered. Never a
     * pick-up refused by BR3, because a pick-up locks the scooter before it looks at it.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail concurrentChange(ObjectOptimisticLockingFailureException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "A trotinete mudou de estado entretanto; tente de novo");
        problem.setProperty("rule", FleetService.SCOOTER_NOT_AVAILABLE);
        return problem;
    }
}
