package org.java.review.accountservice.domain;

public enum AccountStatus {
    CREATED,
    ACTIVATED,
    BLOCKED,
    DELETED;

    public boolean canChangeTo(AccountStatus target) {
        return switch (this) {
            case CREATED, BLOCKED -> target == this || target == ACTIVATED;
            case ACTIVATED -> target == ACTIVATED || target == BLOCKED;
            case DELETED -> false;
        };
    }
}
