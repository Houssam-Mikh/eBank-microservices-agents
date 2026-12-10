package org.java.review.accountservice.dto;

import org.java.review.accountservice.domain.Account;
import org.java.review.accountservice.domain.AccountStatus;
import org.java.review.accountservice.domain.AccountType;

import java.time.LocalDateTime;

public record AccountResponse(
        String id,
        LocalDateTime createdAt,
        Double balance,
        AccountType type,
        AccountStatus status,
        String currency,
        Long customerId
) {
    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getCreatedAt(),
                account.getBalance(),
                account.getType(),
                account.getStatus(),
                account.getCurrency(),
                account.getCustomerId()
        );
    }
}
