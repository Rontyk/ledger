package kz.rontyk.ledger.exception.advice;

import kz.rontyk.ledger.exception.IncompleteProfileException;
import kz.rontyk.ledger.exception.InsufficientFundsException;
import kz.rontyk.ledger.exception.PhoneAlreadyTakenException;
import kz.rontyk.ledger.exception.UserNotFoundException;
import kz.rontyk.ledger.exception.WalletNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Ошибки отдаются в формате ProblemDetail (RFC 9457): type, title, status, detail.
 * Стандартные ошибки Spring MVC (кривой JSON, @Valid, 405 и т.д.) обрабатывает
 * родительский ResponseEntityExceptionHandler в том же формате.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler({UserNotFoundException.class, WalletNotFoundException.class})
    public ProblemDetail handleNotFound(RuntimeException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(PhoneAlreadyTakenException.class)
    public ProblemDetail handlePhoneTaken(PhoneAlreadyTakenException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(InsufficientFundsException.class)
    public ProblemDetail handleInsufficientFunds(InsufficientFundsException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
    }

    @ExceptionHandler({IncompleteProfileException.class, IllegalArgumentException.class})
    public ProblemDetail handleBadRequest(RuntimeException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    // Все остальное: клиенту только общий текст, подробности в лог.
    // В сообщении исключения может оказаться SQL или имена таблиц.
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error");
    }
}
