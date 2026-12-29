package kz.rontyk.ledger.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import kz.rontyk.ledger.constants.MoneyLimits;

public record TopUpRequest(@Positive @Max(value = MoneyLimits.MAX_FOR_ONE_OPERATION) long amount) {
}
