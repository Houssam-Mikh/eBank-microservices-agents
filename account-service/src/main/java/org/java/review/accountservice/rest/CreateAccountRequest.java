package org.java.review.accountservice.rest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.java.review.accountservice.domain.AccountType;

import java.math.BigDecimal;

public record CreateAccountRequest(
        @NotNull @PositiveOrZero BigDecimal initialBalance,
        @NotNull AccountType type,
        @NotBlank String currency,
        @NotNull @Positive Long customerId
) {
}
