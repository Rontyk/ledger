package kz.rontyk.ledger.dto.response;

import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.entities.enums.Currency;

public record WalletResponse(long id, long balance, Currency currency) {

    public static WalletResponse from(Wallet wallet){
        return new WalletResponse(
                wallet.getId(),
                wallet.getMoney(),
                wallet.getCurrency()
        );
    }
}
