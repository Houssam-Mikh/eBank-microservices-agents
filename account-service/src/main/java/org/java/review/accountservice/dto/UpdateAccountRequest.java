package org.java.review.accountservice.dto;

import org.java.review.accountservice.domain.AccountStatus;
import org.java.review.accountservice.domain.AccountType;

public record UpdateAccountRequest(AccountType type, AccountStatus status) {
    public boolean hasChanges() {
        return type != null || status != null;
    }
}
