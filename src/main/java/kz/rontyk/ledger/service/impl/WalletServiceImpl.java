package kz.rontyk.ledger.service.impl;

import kz.rontyk.ledger.dto.response.TransferResponse;
import kz.rontyk.ledger.dto.response.WalletResponse;
import kz.rontyk.ledger.entities.Transfer;
import kz.rontyk.ledger.entities.User;
import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.exception.UserNotFoundException;
import kz.rontyk.ledger.exception.WalletNotFoundException;
import kz.rontyk.ledger.repository.UserRepository;
import kz.rontyk.ledger.service.TransferService;
import kz.rontyk.ledger.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WalletServiceImpl implements WalletService {

    private final UserRepository userRepository;
    private final TransferService transferService;


    @Override
    @Transactional
    public WalletResponse open(UUID keycloakId) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new UserNotFoundException("Profile is not activated, call POST /api/me first"));
        Wallet wallet = user.openWallet();
        userRepository.saveAndFlush(user);
        return WalletResponse.from(wallet);

    }

    @Override
    @Transactional(readOnly = true)
    public WalletResponse getWallet(UUID keycloakId) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new UserNotFoundException("Profile is not activated, call POST /api/me first"));
        if(user.getWallet() == null) throw new WalletNotFoundException("wallet not found");
        return WalletResponse.from(user.getWallet());
    }

    @Override
    @Transactional
    public WalletResponse topUp(UUID keycloakId, long amount) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new UserNotFoundException("Profile is not activated, call POST /api/me first"));
        Wallet wallet = user.getWallet();
        if(wallet == null) throw new WalletNotFoundException("Wallet not found");
        transferService.topUp(wallet.getId(), amount);
        return WalletResponse.from(wallet);
    }

    @Override
    @Transactional
    public TransferResponse p2pByPhone(UUID fromKeycloakId, String toPhone, long amount) {
        User fromUser = userRepository.findByKeycloakId(fromKeycloakId)
                .orElseThrow(() -> new UserNotFoundException("Profile is not activated, call POST /api/me first"));
        Wallet fromWallet = fromUser.getWallet();
        if(fromWallet == null) throw new WalletNotFoundException("You have no wallet, call POST /api/me/wallet");
        User toUser = userRepository.findByPhone(toPhone)
                .orElseThrow(() -> new UserNotFoundException("Recipient not found"));
        Wallet toWallet = toUser.getWallet();
        if(toWallet == null) throw new WalletNotFoundException("Recipient has no wallet");
        Transfer transfer = transferService.p2p(fromWallet.getId(), toWallet.getId(), amount);
        return TransferResponse.from(transfer, toUser.getName() + " " + toUser.getSurname().charAt(0) + ".");
    }
}
