package kz.rontyk.ledger.service.impl;

import kz.rontyk.ledger.entities.Transfer;
import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.entities.enums.SystemWalletCode;
import kz.rontyk.ledger.exception.WalletNotFoundException;
import kz.rontyk.ledger.repository.TransferRepository;
import kz.rontyk.ledger.repository.WalletRepository;
import kz.rontyk.ledger.service.TransferService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TransferServiceImpl implements TransferService {

    private final WalletRepository walletRepository;
    private final TransferRepository transferRepository;

    @Override
    @Transactional
    public Transfer p2p(long fromWalletId, long toWalletId, long money) {
        Wallet fromWallet = walletRepository.findById(fromWalletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found"));
        Wallet toWallet = walletRepository.findById(toWalletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found"));
        Transfer transfer = Transfer.p2p(fromWallet, toWallet, money);
        fromWallet.debit(money);
        toWallet.credit(money);
        transfer.complete();
        transferRepository.save(transfer);
        return transfer;
    }

    @Override
    @Transactional
    public void topUp(long walletId, long amount) {
        Wallet userWallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found"));

        Wallet externalWallet = walletRepository.findBySystemWalletCode(SystemWalletCode.EXTERNAL)
                .orElseThrow(() -> new IllegalStateException("External wallet did not found"));

        Transfer transfer = Transfer.topUp(externalWallet, userWallet, amount);

        userWallet.credit(amount);
        externalWallet.debit(amount);

        transfer.complete();

        transferRepository.save(transfer);

    }
}
