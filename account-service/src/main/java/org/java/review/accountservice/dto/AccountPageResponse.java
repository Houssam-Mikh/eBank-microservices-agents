package org.java.review.accountservice.dto;

import org.java.review.accountservice.domain.Account;
import org.springframework.data.domain.Page;

import java.util.List;

public record AccountPageResponse(
        List<AccountResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static AccountPageResponse from(Page<Account> accounts) {
        return new AccountPageResponse(
                accounts.map(AccountResponse::from).getContent(),
                accounts.getNumber(),
                accounts.getSize(),
                accounts.getTotalElements(),
                accounts.getTotalPages()
        );
    }
}
