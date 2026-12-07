package kz.rontyk.ledger.dto.response;

import kz.rontyk.ledger.entities.Transfer;
import kz.rontyk.ledger.entities.enums.Currency;
import kz.rontyk.ledger.entities.enums.TransferStatus;

import java.time.Instant;

public record TransferResponse(long id, long amount, Currency currency, TransferStatus status, Instant createdAt, String shortName) {
    public static TransferResponse from(Transfer transfer, String shortName) {
        return new TransferResponse(
                transfer.getId(),
                transfer.getMoney(),
                transfer.getCurrency(),
                transfer.getTransferStatus(),
                transfer.getCreatedAt(),
                shortName);
    }
}
