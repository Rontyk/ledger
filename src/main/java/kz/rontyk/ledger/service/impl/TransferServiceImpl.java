package kz.rontyk.ledger.service.impl;

import kz.rontyk.ledger.entities.Transfer;
import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.entities.enums.SystemWalletCode;
import kz.rontyk.ledger.exception.IdempotencyKeyConflictException;
import kz.rontyk.ledger.exception.WalletNotFoundException;
import kz.rontyk.ledger.repository.TransferRepository;
import kz.rontyk.ledger.repository.WalletRepository;
import kz.rontyk.ledger.service.TransferService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransferServiceImpl implements TransferService {

    private final WalletRepository walletRepository;
    private final TransferRepository transferRepository;

    @Override
    @Transactional
    public Transfer p2p(long fromWalletId, long toWalletId, long money, UUID idempotencyKey) {

        long firstId = Math.min(fromWalletId, toWalletId);
        long secondId = Math.max(fromWalletId, toWalletId);

        Wallet first = walletRepository.findByIdForUpdate(firstId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found"));
        Wallet second = walletRepository.findByIdForUpdate(secondId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found"));

        Transfer existTransfer = transferRepository.findByFromWalletIdAndIdempotencyKey(fromWalletId, idempotencyKey).orElse(null);
        if(null != existTransfer){
            if(existTransfer.getToWallet().getId() == toWalletId && existTransfer.getMoney() == money) return existTransfer;
            throw new IdempotencyKeyConflictException("This key is already taken by other transfer");
        }

        Wallet fromWallet = fromWalletId == firstId ? first : second;
        Wallet toWallet = toWalletId == secondId ? second : first;

        Transfer transfer = Transfer.p2p(fromWallet, toWallet, money, idempotencyKey);
        fromWallet.debit(money);
        toWallet.credit(money);
        transfer.complete();
        transferRepository.save(transfer);
        return transfer;
    }

    @Override
    @Transactional
    public void topUp(long walletId, long amount) {
        Wallet userWallet = walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found"));

        Wallet externalWallet = walletRepository.findBySystemWalletCodeForUpdate(SystemWalletCode.EXTERNAL)
                .orElseThrow(() -> new IllegalStateException("External wallet did not found"));

        Transfer transfer = Transfer.topUp(externalWallet, userWallet, amount);

        userWallet.credit(amount);
        externalWallet.debit(amount);

        transfer.complete();

        transferRepository.save(transfer);

    }
}
