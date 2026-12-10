package org.java.review.accountservice.rest;

import org.java.review.accountservice.domain.AccountStatus;
import org.java.review.accountservice.domain.AccountType;

public record UpdateAccountRequest(AccountType type, AccountStatus status) {
}
