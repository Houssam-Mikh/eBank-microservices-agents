package org.java.review.accountservice.rest;

import org.java.review.accountservice.dto.UpdateAccountRequest;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

final class UpdateAccountRequestValidator implements Validator {

    @Override
    public boolean supports(Class<?> type) {
        return UpdateAccountRequest.class.equals(type);
    }

    @Override
    public void validate(Object target, Errors errors) {
        UpdateAccountRequest request = (UpdateAccountRequest) target;
        if (request.type() == null && request.status() == null) {
            errors.reject("emptyAccountUpdate", "Provide at least one of type or status");
        }
    }
}
