package kz.rontyk.ledger.exception;

public class WalletAlreadyExistException extends RuntimeException {
    public WalletAlreadyExistException(String message) {
        super(message);
    }
}
