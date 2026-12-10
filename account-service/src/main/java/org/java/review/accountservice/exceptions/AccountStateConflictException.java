package org.java.review.accountservice.exceptions;

public class AccountStateConflictException extends RuntimeException {
    public AccountStateConflictException(String message) {
        super(message);
    }
}
