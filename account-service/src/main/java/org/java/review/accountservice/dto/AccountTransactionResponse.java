package org.java.review.accountservice.dto;

import org.java.review.accountservice.domain.AccountTransaction;
import org.java.review.accountservice.domain.TransactionType;

import java.time.LocalDateTime;

public record AccountTransactionResponse(
        Long id,
        LocalDateTime dateTime,
        Double amount,
        TransactionType type,
        AccountResponse account
) {
    public static AccountTransactionResponse from(AccountTransaction transaction) {
        return new AccountTransactionResponse(
                transaction.getId(),
                transaction.getDateTime(),
                transaction.getAmount(),
                transaction.getType(),
                AccountResponse.from(transaction.getAccount())
        );
    }
}
