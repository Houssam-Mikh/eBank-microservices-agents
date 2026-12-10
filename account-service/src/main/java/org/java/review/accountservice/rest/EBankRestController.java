package org.java.review.accountservice.rest;

import lombok.AllArgsConstructor;
import org.java.review.accountservice.domain.Account;
import org.java.review.accountservice.domain.AccountTransaction;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.service.EbankServiceDefault;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController()
@RequestMapping("/accounts")
@AllArgsConstructor
public class EBankRestController {


    private EbankServiceDefault ebankService;



    @PostMapping("/save")
    public Account saveNewAccount(double initialBalance, AccountType type, String currency, Long customerId) {
        return ebankService.saveNewAccount(initialBalance, type, currency, customerId);
    }

    @PostMapping("/credit")
    public AccountTransaction credit(String accountId, double amount) {
        return ebankService.credit(accountId, amount);
    }

    @PostMapping("/debit")
    public AccountTransaction debit(String accountId, double amount) {
        return ebankService.debit(accountId, amount);
    }

    @GetMapping("/{accountId}")
    public Account getAccountById(@PathVariable String accountId) {
        return ebankService.getAccountById(accountId);
    }

    @GetMapping("")
    public List<Account> getAllAccounts() {
        return ebankService.getAllAccounts();
    }

}
