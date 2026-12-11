package org.java.review.accountservice.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;

public record AccountListRequest(
        @Pattern(regexp = "[0-9]+")
        @DecimalMin("1")
        @DecimalMax("9223372036854775807")
        String customerId
) {
}
