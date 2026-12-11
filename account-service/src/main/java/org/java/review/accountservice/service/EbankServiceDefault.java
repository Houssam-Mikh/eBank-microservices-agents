package org.java.review.accountservice.service;

import lombok.AllArgsConstructor;
import org.java.review.accountservice.exceptions.AccountNotActiveException;
import org.java.review.accountservice.exceptions.AccountNotFoundException;
import org.java.review.accountservice.exceptions.AccountStateConflictException;
import org.java.review.accountservice.exceptions.BalanceNotSufficientException;
import org.java.review.accountservice.exceptions.InvalidAccountStatusException;
import org.java.review.accountservice.exceptions.InvalidAmountException;
import org.java.review.accountservice.domain.*;
import org.java.review.accountservice.repository.AccountRepository;
import org.java.review.accountservice.repository.TransactionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;


@Service @AllArgsConstructor
public class EbankServiceDefault {


    // CQRS pattern: (Command Query Responsibility Segregation)
    // is to separate the read and write operations into different classes - each will handle a different type

    private AccountRepository accountRepository;
    private TransactionRepository transactionRepository;

    @Transactional
    public Account saveNewAccount(double initialBalance, AccountType type, String currency, Long customerId) {
        if (!Double.isFinite(initialBalance) || initialBalance < 0) {
            throw new InvalidAmountException("Initial balance must be finite and nonnegative");
        }
        accountRepository.lockCustomerAccounts(customerId);
        requireAvailableType(customerId, type);
        return createAccount(UUID.randomUUID().toString(), initialBalance, type, currency, customerId);
    }

    @Transactional
    public Account provisionInitialAccount(Long customerId, UUID accountId, AccountType type) {
        accountRepository.lockCustomerAccounts(customerId);
        String id = accountId.toString();
        var existing = accountRepository.findById(id);
        if (existing.isPresent()) {
            Account account = existing.get();
            if (!customerId.equals(account.getCustomerId()) || account.getClosedAt() != null) {
                throw new AccountStateConflictException("Initial account reservation cannot be reused");
            }
            return account;
        }
        if (accountRepository.countByCustomerIdAndClosedAtIsNull(customerId) != 0) {
            throw new AccountStateConflictException("Customer ID already has an open account");
        }
        return createAccount(id, 0.0, type, "MAD", customerId);
    }

    private Account createAccount(String id, double initialBalance, AccountType type, String currency, Long customerId) {
        Account account = Account.builder()
                .id(id)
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

        validateMovementAmount(amount);

        Account account = getActivatedAccountForUpdate(accountId);
        double updatedBalance = account.getBalance() + amount;
        if (!Double.isFinite(updatedBalance)) {
            throw new InvalidAmountException("Credit would exceed the supported balance range");
        }
        account.setBalance(updatedBalance);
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

        validateMovementAmount(amount);
        Account account = getActivatedAccountForUpdate(accountId);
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

    @Transactional
    public Account updateAccount(String accountId, AccountType type, AccountStatus status) {
        if (status == AccountStatus.DELETED) {
            throw new InvalidAccountStatusException("Use DELETE to close an account");
        }
        Account account = getAccountForUpdate(accountId);
        AccountStatus currentStatus = account.getStatus();
        if (status != null && (currentStatus == null || !currentStatus.canChangeTo(status))) {
            throw new AccountStateConflictException("Account status cannot change from " + currentStatus + " to " + status);
        }
        if (type != null && type != account.getType()) {
            accountRepository.lockCustomerAccounts(account.getCustomerId());
            requireAvailableType(account.getCustomerId(), type);
            account.setType(type);
        }
        if (status != null) {
            account.setStatus(status);
        }
        return accountRepository.save(account);
    }

    @Transactional
    public void deleteAccount(String accountId) {
        Account account = getAccountForUpdate(accountId);
        if (account.getBalance() == null || account.getBalance() != 0.0) {
            throw new AccountStateConflictException("Account balance must be zero before deletion");
        }
        accountRepository.lockCustomerAccounts(account.getCustomerId());
        if (accountRepository.countByCustomerIdAndClosedAtIsNull(account.getCustomerId()) <= 1) {
            throw new AccountStateConflictException("A customer must keep at least one open account");
        }
        account.setStatus(AccountStatus.DELETED);
        account.setClosedAt(LocalDateTime.now());
        accountRepository.save(account);
    }

    public Account getAccountById(String accountId) {
        return accountRepository.findByIdAndClosedAtIsNull(accountId)
                .orElseThrow(() -> new AccountNotFoundException("AccountNotFound"));
    }

    @Transactional(readOnly = true)
    public Page<AccountTransaction> getAccountTransactions(String accountId, int page, int size) {
        getAccountById(accountId);
        PageRequest newestFirst = PageRequest.of(page, size, Sort.Direction.DESC, "dateTime", "id");
        return transactionRepository.findByAccountId(accountId, newestFirst);
    }

    public List<Account> getAllAccounts(){
        return accountRepository.findAllByClosedAtIsNull();
    }

    public List<Account> getAccountsByCustomerId(Long customerId) {
        return accountRepository.findAllByCustomerIdAndClosedAtIsNullOrderByCreatedAtAscIdAsc(customerId);
    }

    private void requireAvailableType(Long customerId, AccountType type) {
        if (accountRepository.existsByCustomerIdAndTypeAndClosedAtIsNull(customerId, type)) {
            throw new AccountStateConflictException("Customer already has an open " + type);
        }
    }

    private Account getAccountForUpdate(String accountId) {
        return accountRepository.findForUpdateByIdAndClosedAtIsNull(accountId)
                .orElseThrow(() -> new AccountNotFoundException("AccountNotFound"));
    }

    private Account getActivatedAccountForUpdate(String accountId) {
        Account account = getAccountForUpdate(accountId);
        if (account.getStatus() != AccountStatus.ACTIVATED) {
            throw new AccountNotActiveException();
        }
        return account;
    }

    private void validateMovementAmount(double amount) {
        if (!Double.isFinite(amount) || amount <= 0) {
            throw new InvalidAmountException("Amount must be finite and greater than zero");
        }
    }

}
