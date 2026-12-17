package kz.rontyk.ledger.service;


import kz.rontyk.ledger.entities.Transfer;

import java.util.UUID;

public interface TransferService {
    Transfer p2p(long fromWalletId, long toWalletId, long money, UUID idempotencyKey);
    void topUp(long walletId, long amount);
}
