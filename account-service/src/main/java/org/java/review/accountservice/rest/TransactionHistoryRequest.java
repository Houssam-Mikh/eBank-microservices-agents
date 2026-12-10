package org.java.review.accountservice.rest;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record TransactionHistoryRequest(
        @Schema(defaultValue = "0") @PositiveOrZero @Max(Integer.MAX_VALUE / MAX_PAGE_SIZE) Integer page,
        @Schema(defaultValue = "20") @Positive @Max(MAX_PAGE_SIZE) Integer size
) {
    private static final int MAX_PAGE_SIZE = 100;

    public TransactionHistoryRequest {
        if (page == null) {
            page = 0;
        }
        if (size == null) {
            size = 20;
        }
    }
}
