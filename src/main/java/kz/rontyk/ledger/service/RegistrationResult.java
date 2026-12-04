package kz.rontyk.ledger.service;

import kz.rontyk.ledger.dto.response.UserResponse;

/** Юзер и признак, создан ли он этим вызовом. Какой HTTP-код отдать, решает контроллер. */
public record RegistrationResult(UserResponse user, boolean created) {
}
