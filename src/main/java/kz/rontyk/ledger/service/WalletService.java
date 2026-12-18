package kz.rontyk.ledger.service;

import kz.rontyk.ledger.dto.response.TransferHistoryResponse;
import kz.rontyk.ledger.dto.response.TransferResponse;
import kz.rontyk.ledger.dto.response.WalletResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface WalletService {
    WalletResponse open(UUID keycloakId);
    WalletResponse getWallet(UUID keycloakId);
    WalletResponse topUp(UUID keycloakId, long amount);
    TransferResponse p2pByPhone(UUID fromKeycloakId, String toPhone, long amount, UUID idempotencyKey);
    Page<TransferHistoryResponse> transferHistory(UUID keycloakId, Pageable pageable);
}
