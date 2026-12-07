package kz.rontyk.ledger.service;


import kz.rontyk.ledger.entities.Transfer;

public interface TransferService {
    Transfer p2p(long fromWalletId, long toWalletId, long money);
    void topUp(long walletId, long amount);
}
