package kz.rontyk.ledger.controller;

import jakarta.validation.Valid;
import kz.rontyk.ledger.dto.request.P2pRequest;
import kz.rontyk.ledger.dto.response.TransferHistoryResponse;
import kz.rontyk.ledger.dto.response.TransferResponse;
import kz.rontyk.ledger.security.KeycloakProfile;
import kz.rontyk.ledger.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/transfers")
public class TransferController {

    private final WalletService walletService;

    @PostMapping("/p2p")
    public ResponseEntity<TransferResponse> p2p(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody P2pRequest p2pRequest, @RequestHeader("Idempotency-Key") UUID idempotencyKey) {
        TransferResponse transferResponse = walletService.p2pByPhone(KeycloakProfile.keycloakId(jwt), p2pRequest.toPhone(), p2pRequest.amount(), idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(transferResponse);
    }

    @GetMapping("/history")
    public Page<TransferHistoryResponse> history(@AuthenticationPrincipal Jwt jwt, @PageableDefault(size = 20, sort = {"createdAt", "id"},
            direction = Sort.Direction.DESC)
    Pageable pageable){
        return walletService.transferHistory(KeycloakProfile.keycloakId(jwt), pageable);
    }

}
