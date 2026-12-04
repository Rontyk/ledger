package kz.rontyk.ledger.exception;

public class PhoneAlreadyTakenException extends RuntimeException {
    public PhoneAlreadyTakenException(String message) {
        super(message);
    }
}
