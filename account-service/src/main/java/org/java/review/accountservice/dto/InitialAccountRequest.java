package org.java.review.accountservice.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.java.review.accountservice.domain.AccountType;

import java.util.UUID;

public record InitialAccountRequest(
        @NotNull @Positive Long customerId,
        @NotNull UUID accountId,
        @NotNull AccountType type
) {
}
