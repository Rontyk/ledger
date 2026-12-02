package kz.rontyk.ledger.controller;

import kz.rontyk.ledger.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping
public class Controller {

    private final UserService userService;

    @GetMapping("/api/me")
    public ResponseEntity<Void> me(@AuthenticationPrincipal Jwt jwt) {
        HttpStatus httpStatus = userService.findUserByKeycloakId(jwt);
        return ResponseEntity.status(httpStatus).build();
    }

    @PostMapping("/api/me")
    public ResponseEntity<Void> create(@AuthenticationPrincipal Jwt jwt){
        HttpStatus httpStatus = userService.findOrCreateUserByKeycloakId(jwt);
        return ResponseEntity.status(httpStatus).build();
    }
}
