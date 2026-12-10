package org.java.review.accountservice.exceptions;

public class AccountNotActiveException extends RuntimeException {
    public AccountNotActiveException() {
        super("Account must be activated before it can be credited or debited");
    }
}
