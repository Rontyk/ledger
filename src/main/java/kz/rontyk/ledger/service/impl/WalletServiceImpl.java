package kz.rontyk.ledger.service.impl;

import kz.rontyk.ledger.dto.response.TransferHistoryResponse;
import kz.rontyk.ledger.dto.response.TransferResponse;
import kz.rontyk.ledger.dto.response.WalletResponse;
import kz.rontyk.ledger.entities.Transfer;
import kz.rontyk.ledger.entities.User;
import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.exception.UserNotFoundException;
import kz.rontyk.ledger.exception.WalletNotFoundException;
import kz.rontyk.ledger.repository.TransferRepository;
import kz.rontyk.ledger.repository.UserRepository;
import kz.rontyk.ledger.service.TransferService;
import kz.rontyk.ledger.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class WalletServiceImpl implements WalletService {

    private final UserRepository userRepository;
    private final TransferService transferService;
    private final TransferRepository transferRepository;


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
        if(user.getWallet() == null) throw new WalletNotFoundException("You have no wallet, call POST /api/me/wallet");
        return WalletResponse.from(user.getWallet());
    }

    @Override
    @Transactional
    public WalletResponse topUp(UUID keycloakId, long amount) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new UserNotFoundException("Profile is not activated, call POST /api/me first"));
        Wallet wallet = user.getWallet();
        if(wallet == null) throw new WalletNotFoundException("You have no wallet, call POST /api/me/wallet");
        transferService.topUp(wallet.getId(), amount);
        return WalletResponse.from(wallet);
    }

    @Override
    @Transactional
    public TransferResponse p2pByPhone(UUID fromKeycloakId, String toPhone, long amount, UUID idempotencyKey) {
        User fromUser = userRepository.findByKeycloakId(fromKeycloakId)
                .orElseThrow(() -> new UserNotFoundException("Profile is not activated, call POST /api/me first"));
        Wallet fromWallet = fromUser.getWallet();
        if(fromWallet == null) throw new WalletNotFoundException("You have no wallet, call POST /api/me/wallet");
        User toUser = userRepository.findByPhone(toPhone)
                .orElseThrow(() -> new UserNotFoundException("Recipient not found"));
        Wallet toWallet = toUser.getWallet();
        if(toWallet == null) throw new WalletNotFoundException("Recipient has no wallet");
        Transfer transfer = transferService.p2p(fromWallet.getId(), toWallet.getId(), amount, idempotencyKey);
        return TransferResponse.from(transfer, toUser.nameForHistory());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<TransferHistoryResponse> transferHistory(UUID keycloakId, Pageable pageable) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new UserNotFoundException(
                        "Profile is not activated, call POST /api/me first"
                ));

        Wallet wallet = user.getWallet();
        if (wallet == null) {
            throw new WalletNotFoundException("You have no wallet, call POST /api/me/wallet");
        }

        Page<Transfer> transfers = transferRepository.findHistory(wallet.getId(), pageable);

        Set<Long> walletIds = transfers.stream()
                .flatMap(t -> Stream.of(
                        t.getFromWallet().getId(),
                        t.getToWallet().getId()
                ))
                .collect(Collectors.toSet());

        List<User> users = userRepository.findByWalletIdIn(walletIds);

        Map<Long, User> usersByWalletId = new HashMap<>();

        for (User u : users) {
            usersByWalletId.put(u.getWallet().getId(), u);
        }

        return transfers.map(t -> TransferHistoryResponse.from(
                t,
                usersByWalletId.get(t.getFromWallet().getId()),
                usersByWalletId.get(t.getToWallet().getId()),
                Objects.equals(t.getFromWallet().getId(), wallet.getId())
        ));
    }
}
