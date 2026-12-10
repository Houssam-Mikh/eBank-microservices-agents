package org.java.review.accountservice.rest;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.exceptions.AccountNotActiveException;
import org.java.review.accountservice.exceptions.AccountNotFoundException;
import org.java.review.accountservice.exceptions.InvalidAccountStatusException;
import org.java.review.accountservice.service.EbankServiceDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController()
@RequestMapping("/accounts")
@Tag(name = "accounts controller")
@AllArgsConstructor
public class EBankRestController {


    private EbankServiceDefault ebankService;



    @PostMapping("/save")
    public AccountResponse saveNewAccount(double initialBalance, AccountType type, String currency, Long customerId) {
        return AccountResponse.from(ebankService.saveNewAccount(initialBalance, type, currency, customerId));
    }

    @PostMapping("/credit")
    public AccountTransactionResponse credit(String accountId, double amount) {
        return AccountTransactionResponse.from(ebankService.credit(accountId, amount));
    }

    @PostMapping("/debit")
    public AccountTransactionResponse debit(String accountId, double amount) {
        return AccountTransactionResponse.from(ebankService.debit(accountId, amount));
    }

    @GetMapping("/{accountId}")
    public AccountResponse getAccountById(@PathVariable String accountId) {
        return AccountResponse.from(ebankService.getAccountById(accountId));
    }

    @GetMapping("")
    public List<AccountResponse> getAllAccounts() {
        return ebankService.getAllAccounts().stream()
                .map(AccountResponse::from)
                .toList();
    }

    @PatchMapping("/{accountId}")
    public AccountResponse updateAccount(@PathVariable String accountId, @RequestBody UpdateAccountRequest request) {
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

    @ExceptionHandler(AccountNotActiveException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleAccountNotActive(AccountNotActiveException exception) {
        return Map.of("errorMessage", exception.getMessage());
    }

    @ExceptionHandler(InvalidAccountStatusException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleInvalidAccountStatus(InvalidAccountStatusException exception) {
        return Map.of("errorMessage", exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity handleException(Exception e) {
        return ResponseEntity.internalServerError().body(Map.of("errorMessage",e.getMessage()));
    }

}
