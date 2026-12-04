package kz.rontyk.ledger.controller;

import kz.rontyk.ledger.dto.response.UserResponse;
import kz.rontyk.ledger.security.KeycloakProfile;
import kz.rontyk.ledger.service.RegistrationResult;
import kz.rontyk.ledger.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/me")
public class MeController {

    private final UserService userService;

    @GetMapping
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.getByKeycloakId(KeycloakProfile.keycloakId(jwt));
    }

    @PostMapping
    public ResponseEntity<UserResponse> activate(@AuthenticationPrincipal Jwt jwt) {
        RegistrationResult result = userService.activate(KeycloakProfile.from(jwt));
        if (result.created()) {
            return ResponseEntity.created(URI.create("/api/me")).body(result.user());
        }
        return ResponseEntity.ok(result.user());
    }
}
