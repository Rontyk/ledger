package kz.rontyk.ledger.service;

import kz.rontyk.ledger.dto.response.UserResponse;

public record RegistrationResult(UserResponse user, boolean created) {
}
