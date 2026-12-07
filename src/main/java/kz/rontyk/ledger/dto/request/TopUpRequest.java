package kz.rontyk.ledger.dto.request;

import jakarta.validation.constraints.Positive;

public record TopUpRequest(@Positive long amount) {
}
