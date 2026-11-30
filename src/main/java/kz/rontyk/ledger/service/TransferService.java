package kz.rontyk.ledger.service;


public interface TransferService {
    void p2p(long fromWalletId, long toWalletId, long money);
    void topUp(long walletId, long amount);
}
