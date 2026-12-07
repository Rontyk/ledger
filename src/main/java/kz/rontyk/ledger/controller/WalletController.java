package kz.rontyk.ledger.controller;

import jakarta.validation.Valid;
import kz.rontyk.ledger.dto.request.TopUpRequest;
import kz.rontyk.ledger.dto.response.WalletResponse;
import kz.rontyk.ledger.security.KeycloakProfile;
import kz.rontyk.ledger.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/me/wallet")
public class WalletController {

    private final WalletService walletService;

    @GetMapping
    public WalletResponse get(@AuthenticationPrincipal Jwt jwt) {
        return walletService.getWallet(KeycloakProfile.keycloakId(jwt));
    }

    @PostMapping
    public ResponseEntity<WalletResponse> createWallet(@AuthenticationPrincipal Jwt jwt) {
        WalletResponse walletResponse = walletService.open(KeycloakProfile.keycloakId(jwt));
        return ResponseEntity.created(URI.create("/api/me/wallet")).body(walletResponse);
    }

    @PostMapping("/top-up")
    public WalletResponse topUp(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TopUpRequest request) {
        return walletService.topUp(KeycloakProfile.keycloakId(jwt), request.amount());
    }

}
