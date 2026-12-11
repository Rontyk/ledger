package kz.rontyk.ledger.dto.response;

import kz.rontyk.ledger.entities.Transfer;
import kz.rontyk.ledger.entities.User;
import kz.rontyk.ledger.entities.enums.Currency;
import kz.rontyk.ledger.entities.enums.SystemWalletCode;
import kz.rontyk.ledger.entities.enums.TransferStatus;
import kz.rontyk.ledger.entities.enums.TransferType;

import java.time.Instant;

public record TransferHistoryResponse(
        long id,
        String amount,
        Currency currency,
        TransferStatus transferStatus,
        TransferType transferType,
        Instant createdAt,
        String fromUserName,
        String toUserName
) {
    public static TransferHistoryResponse from(
            Transfer transfer,
            User fromUser,
            User toUser,
            boolean isSender
    ) {
        String amount = (isSender ? "-" : "+") + transfer.getMoney();

        String fromUserName;
        String toUserName;

        if (transfer.getFromWallet().getSystemWalletCode() == SystemWalletCode.EXTERNAL) {
            fromUserName = "Transfer from other bank";
        } else {
            fromUserName = fromUser != null
                    ? fromUser.nameForHistory()
                    : null;
        }

        toUserName = toUser != null
                ? toUser.nameForHistory()
                : null;

        return new TransferHistoryResponse(
                transfer.getId(),
                amount,
                transfer.getCurrency(),
                transfer.getTransferStatus(),
                transfer.getTransferType(),
                transfer.getCreatedAt(),
                fromUserName,
                toUserName
        );
    }
}
