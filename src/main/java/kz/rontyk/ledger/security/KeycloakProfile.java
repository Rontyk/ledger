package kz.rontyk.ledger.security;

import kz.rontyk.ledger.exception.IncompleteProfileException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/**
 * Данные юзера из access token Keycloak. Подпись, срок, iss и aud к этому моменту
 * уже проверил Spring Security, здесь только достаем нужные claims.
 */
public record KeycloakProfile(UUID keycloakId, String name, String surname, String phone) {

    public static UUID keycloakId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    public static KeycloakProfile from(Jwt jwt) {
        return new KeycloakProfile(
                keycloakId(jwt),
                required(jwt, "given_name"),
                required(jwt, "family_name"),
                required(jwt, "phone"));
    }

    private static String required(Jwt jwt, String claim) {
        String value = jwt.getClaimAsString(claim);
        if (value == null || value.isBlank()) {
            throw new IncompleteProfileException("Claim '" + claim + "' is missing in the token");
        }
        return value;
    }
}
