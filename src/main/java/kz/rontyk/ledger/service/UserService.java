package kz.rontyk.ledger.service;

import kz.rontyk.ledger.entities.User;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public interface UserService {
    User findOrCreateUserByKeycloakId(Jwt jwt);
    User findUserByKeycloakId(Jwt jwt);
}
