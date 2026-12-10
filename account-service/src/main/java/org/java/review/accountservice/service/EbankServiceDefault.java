package org.java.review.accountservice.service;

import lombok.AllArgsConstructor;
import org.java.review.accountservice.exceptions.AccountNotFoundException;
import org.java.review.accountservice.exceptions.BalanceNotSufficientException;
import org.java.review.accountservice.exceptions.InvalidAmountException;
import org.java.review.accountservice.domain.*;
import org.java.review.accountservice.repository.AccountRepository;
import org.java.review.accountservice.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


@Service @AllArgsConstructor
public class EbankServiceDefault {


    //TODO: create and use DTOs instead of directly injecting the entities


    // CQRS pattern: (Command Query Responsibility Segregation)
    // is to separate the read and write operations into different classes - each will handle a different type

    private AccountRepository accountRepository;
    private TransactionRepository transactionRepository;

    @Transactional
    public Account saveNewAccount(double initialBalance, AccountType type, String currency, Long customerId) {
        if(initialBalance < 0) {
            throw  new InvalidAmountException("The amount should be higher than or equal to ZERO");
        }
        Account account = Account.builder()
                .id(UUID.randomUUID().toString())
                .balance(initialBalance)
                .type(type)
                .status(AccountStatus.CREATED)
                .createdAt(LocalDateTime.now())
                .currency(currency)
                .customerId(customerId)
                .build();
        Account savedAccount = accountRepository.save(account);

        //create and save the initial transaction (credit the initial amount should be saved)
        AccountTransaction transaction = AccountTransaction.builder()
                .amount(initialBalance)
                .type(TransactionType.CREDIT)
                .dateTime(LocalDateTime.now())
                .account(savedAccount)
                .build();

        transactionRepository.save(transaction);
        return savedAccount;
    }

    @Transactional
    public AccountTransaction credit(String accountId, double amount){

        if(amount < 0 ) {
            throw new InvalidAmountException("Credit amount should be positive");
        }

        Account account = getAccountById(accountId);
        account.setBalance(
                account.getBalance() + amount
        );
        Account savedAccount =  accountRepository.save(account);

        AccountTransaction transaction = AccountTransaction.builder()
                .account(savedAccount)
                .amount(amount)
                .type(TransactionType.CREDIT)
                .dateTime(LocalDateTime.now())
                .build();

        return transactionRepository.save(transaction);
    }

    @Transactional
    public AccountTransaction debit(String accountId, double amount){

        if(amount < 0 ) {
            throw new InvalidAmountException("Debit amount should be positive");
        }
        Account account = getAccountById(accountId);
        if(account.getBalance() < amount){
            throw new BalanceNotSufficientException("Balance Not Sufficient");
        }
        account.setBalance(
                account.getBalance() - amount
        );
        Account savedAccount =  accountRepository.save(account);

        AccountTransaction transaction = AccountTransaction.builder()
                .account(savedAccount)
                .amount(amount)
                .type(TransactionType.DEBIT)
                .dateTime(LocalDateTime.now())
                .build();

        return transactionRepository.save(transaction);
    }

    public Account getAccountById(String accountId) {
        Optional<Account> optionalAccount = accountRepository.findById(accountId);
        return optionalAccount.orElseThrow(
                ()-> new AccountNotFoundException("AccountNotFound")
        );
    }

    public List<Account> getAllAccounts(){
        return accountRepository.findAll();
    }

}
