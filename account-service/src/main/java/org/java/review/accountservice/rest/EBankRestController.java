package org.java.review.accountservice.rest;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.java.review.accountservice.dto.AccountMovementRequest;
import org.java.review.accountservice.dto.AccountListRequest;
import org.java.review.accountservice.dto.AccountResponse;
import org.java.review.accountservice.dto.AccountTransactionResponse;
import org.java.review.accountservice.dto.CreateAccountRequest;
import org.java.review.accountservice.dto.InitialAccountRequest;
import org.java.review.accountservice.dto.TransactionHistoryRequest;
import org.java.review.accountservice.dto.TransactionHistoryResponse;
import org.java.review.accountservice.dto.UpdateAccountRequest;
import org.java.review.accountservice.domain.Account;
import org.java.review.accountservice.exceptions.AccountNotActiveException;
import org.java.review.accountservice.exceptions.AccountNotFoundException;
import org.java.review.accountservice.exceptions.AccountStateConflictException;
import org.java.review.accountservice.exceptions.InvalidAccountStatusException;
import org.java.review.accountservice.exceptions.InvalidAmountException;
import org.java.review.accountservice.service.EbankServiceDefault;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController()
@RequestMapping("/accounts")
@Tag(name = "accounts controller")
@AllArgsConstructor
public class EBankRestController {


    private EbankServiceDefault ebankService;

    @InitBinder("updateAccountRequest")
    void initUpdateBinder(WebDataBinder binder) {
        binder.addValidators(new UpdateAccountRequestValidator());
    }

    @PostMapping("/save")
    public AccountResponse saveNewAccount(@Valid @ModelAttribute @ParameterObject CreateAccountRequest request) {
        return AccountResponse.from(ebankService.saveNewAccount(
                request.initialBalance().doubleValue(), request.type(), request.currency(), request.customerId()));
    }

    @Hidden
    @PutMapping("/internal/initial-account")
    public AccountResponse provisionInitialAccount(@Valid @RequestBody InitialAccountRequest request) {
        return AccountResponse.from(ebankService.provisionInitialAccount(
                request.customerId(), request.accountId(), request.type()));
    }

    @PostMapping("/credit")
    public AccountTransactionResponse credit(@Valid @ModelAttribute @ParameterObject AccountMovementRequest request) {
        return AccountTransactionResponse.from(ebankService.credit(request.accountId(), request.amount().doubleValue()));
    }

    @PostMapping("/debit")
    public AccountTransactionResponse debit(@Valid @ModelAttribute @ParameterObject AccountMovementRequest request) {
        return AccountTransactionResponse.from(ebankService.debit(request.accountId(), request.amount().doubleValue()));
    }

    @GetMapping("/{accountId}")
    public AccountResponse getAccountById(@PathVariable String accountId) {
        return AccountResponse.from(ebankService.getAccountById(accountId));
    }

    @GetMapping("/{accountId}/transactions")
    public TransactionHistoryResponse getAccountTransactions(
            @PathVariable String accountId, @Valid @ModelAttribute @ParameterObject TransactionHistoryRequest request) {
        return TransactionHistoryResponse.from(
                ebankService.getAccountTransactions(accountId, request.page(), request.size()));
    }

    @GetMapping("")
    public List<AccountResponse> getAllAccounts(@Valid @ModelAttribute @ParameterObject AccountListRequest request) {
        List<Account> accounts = request.customerId() == null
                ? ebankService.getAllAccounts()
                : ebankService.getAccountsByCustomerId(Long.parseLong(request.customerId()));
        return accounts.stream()
                .map(AccountResponse::from)
                .toList();
    }

    @PatchMapping("/{accountId}")
    public AccountResponse updateAccount(@PathVariable String accountId, @Valid @RequestBody UpdateAccountRequest request) {
        return AccountResponse.from(ebankService.updateAccount(accountId, request.type(), request.status()));
    }

    @DeleteMapping("/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@PathVariable String accountId) {
        ebankService.deleteAccount(accountId);
    }

    @ExceptionHandler(AccountNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleAccountNotFound(AccountNotFoundException exception) {
        return Map.of("errorMessage", exception.getMessage());
    }

    @ExceptionHandler({AccountNotActiveException.class, AccountStateConflictException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleAccountConflict(RuntimeException exception) {
        return Map.of("errorMessage", exception.getMessage());
    }

    @ExceptionHandler({InvalidAccountStatusException.class, InvalidAmountException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleInvalidRequest(RuntimeException exception) {
        return Map.of("errorMessage", exception.getMessage());
    }

    @ExceptionHandler(BindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleInvalidParameters(BindException exception) {
        FieldError fieldError = exception.getFieldError();
        if (fieldError != null) {
            String reason = fieldError.isBindingFailure() ? "has an invalid value" : fieldError.getDefaultMessage();
            return Map.of("errorMessage", fieldError.getField() + " " + reason);
        }
        return Map.of("errorMessage", exception.getAllErrors().getFirst().getDefaultMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleUnreadableBody() {
        return Map.of("errorMessage", "Request body is missing or invalid");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity handleException(Exception e) {
        return ResponseEntity.internalServerError().body(Map.of("errorMessage",e.getMessage()));
    }

}
