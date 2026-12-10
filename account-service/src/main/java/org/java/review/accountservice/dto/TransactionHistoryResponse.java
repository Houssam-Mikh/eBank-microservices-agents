package org.java.review.accountservice.dto;

import org.java.review.accountservice.domain.AccountTransaction;
import org.springframework.data.domain.Page;

import java.util.List;

public record TransactionHistoryResponse(
        List<AccountTransactionResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static TransactionHistoryResponse from(Page<AccountTransaction> transactions) {
        return new TransactionHistoryResponse(
                transactions.map(AccountTransactionResponse::from).getContent(),
                transactions.getNumber(),
                transactions.getSize(),
                transactions.getTotalElements(),
                transactions.getTotalPages()
        );
    }
}
