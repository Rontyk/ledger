package kz.rontyk.ledger.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record P2pRequest(@NotBlank String toPhone, @Positive long amount) {
}
