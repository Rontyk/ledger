package kz.rontyk.ledger.service;

import kz.rontyk.ledger.dto.response.UserResponse;
import kz.rontyk.ledger.security.KeycloakProfile;

import java.util.UUID;

public interface UserService {

    RegistrationResult activate(KeycloakProfile profile);

    UserResponse getByKeycloakId(UUID keycloakId);
}
