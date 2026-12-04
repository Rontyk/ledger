package kz.rontyk.ledger.dto.response;

import kz.rontyk.ledger.entities.User;

import java.util.UUID;

public record UserResponse(Long id, UUID keycloakId, String name, String surname, String phone, boolean hasWallet) {

    // getWallet() != null не загружает кошелек: lazy-прокси проверяется без запроса в базу
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getKeycloakId(),
                user.getName(),
                user.getSurname(),
                user.getPhone(),
                user.getWallet() != null);
    }
}
