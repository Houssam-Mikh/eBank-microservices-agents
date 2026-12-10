package org.java.review.accountservice.service;

import org.java.review.accountservice.domain.Account;
import org.java.review.accountservice.domain.AccountStatus;
import org.java.review.accountservice.domain.AccountTransaction;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.domain.TransactionType;
import org.java.review.accountservice.exceptions.AccountNotFoundException;
import org.java.review.accountservice.exceptions.BalanceNotSufficientException;
import org.java.review.accountservice.exceptions.InvalidAmountException;
import org.java.review.accountservice.repository.AccountRepository;
import org.java.review.accountservice.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EbankServiceDefaultTest {

    private static final String ACCOUNT_ID = "account-1";

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private EbankServiceDefault service;

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 125.50})
    void savesNewAccountAndRecordsInitialCredit(double initialBalance) {
        when(accountRepository.save(any(Account.class))).thenAnswer(call -> call.getArgument(0));

        Account account = service.saveNewAccount(initialBalance, AccountType.SAVING_ACCOUNT, "MAD", 1L);

        verify(accountRepository).save(account);
        assertThat(account.getId()).isNotBlank();
        assertThat(account.getCreatedAt()).isNotNull();
        assertThat(account.getBalance()).isEqualTo(initialBalance);
        assertThat(account.getType()).isEqualTo(AccountType.SAVING_ACCOUNT);
        assertThat(account.getStatus()).isEqualTo(AccountStatus.CREATED);
        assertThat(account.getCurrency()).isEqualTo("MAD");
        assertThat(account.getCustomerId()).isEqualTo(1L);
        assertRecordedTransaction(account, initialBalance, TransactionType.CREDIT);
    }

    @Test
    void rejectsNegativeInitialBalanceBeforeAccessingRepositories() {
        assertThrows(InvalidAmountException.class,
                () -> service.saveNewAccount(-1.0, AccountType.SAVING_ACCOUNT, "MAD", 1L));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void creditsBalanceAndReturnsPersistedTransaction() {
        Account account = Account.builder().id(ACCOUNT_ID).balance(100.0).build();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);
        when(transactionRepository.save(any(AccountTransaction.class))).thenAnswer(call -> call.getArgument(0));

        AccountTransaction result = service.credit(ACCOUNT_ID, 25.50);

        assertThat(account.getBalance()).isEqualTo(125.50);
        verify(accountRepository).save(account);
        assertThat(result).isSameAs(assertRecordedTransaction(account, 25.50, TransactionType.CREDIT));
    }

    @Test
    void rejectsNegativeCreditBeforeAccessingRepositories() {
        assertThrows(InvalidAmountException.class, () -> service.credit(ACCOUNT_ID, -1.0));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @ParameterizedTest
    @ValueSource(doubles = {25.50, 100.0})
    void debitsBalanceAndReturnsPersistedTransaction(double amount) {
        Account account = Account.builder().id(ACCOUNT_ID).balance(100.0).build();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);
        when(transactionRepository.save(any(AccountTransaction.class))).thenAnswer(call -> call.getArgument(0));

        AccountTransaction result = service.debit(ACCOUNT_ID, amount);

        assertThat(account.getBalance()).isEqualTo(100.0 - amount);
        verify(accountRepository).save(account);
        assertThat(result).isSameAs(assertRecordedTransaction(account, amount, TransactionType.DEBIT));
    }

    @Test
    void rejectsNegativeDebitBeforeAccessingRepositories() {
        assertThrows(InvalidAmountException.class, () -> service.debit(ACCOUNT_ID, -1.0));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsDebitExceedingBalanceWithoutPersistingChanges() {
        Account account = Account.builder().id(ACCOUNT_ID).balance(100.0).build();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThrows(BalanceNotSufficientException.class, () -> service.debit(ACCOUNT_ID, 101.0));

        assertThat(account.getBalance()).isEqualTo(100.0);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void findsAccountById() {
        Account account = Account.builder().id(ACCOUNT_ID).build();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThat(service.getAccountById(ACCOUNT_ID)).isSameAs(account);
    }

    @Test
    void throwsWhenAccountDoesNotExist() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.getAccountById(ACCOUNT_ID));
    }

    @Test
    void listsAllAccounts() {
        Account first = Account.builder().id(ACCOUNT_ID).build();
        Account second = Account.builder().id("account-2").build();
        when(accountRepository.findAll()).thenReturn(List.of(first, second));

        assertThat(service.getAllAccounts()).containsExactly(first, second);
    }

    private AccountTransaction assertRecordedTransaction(Account account, double amount, TransactionType type) {
        ArgumentCaptor<AccountTransaction> captor = ArgumentCaptor.forClass(AccountTransaction.class);
        verify(transactionRepository).save(captor.capture());

        AccountTransaction transaction = captor.getValue();
        assertThat(transaction.getAccount()).isSameAs(account);
        assertThat(transaction.getAmount()).isEqualTo(amount);
        assertThat(transaction.getType()).isEqualTo(type);
        assertThat(transaction.getDateTime()).isNotNull();
        return transaction;
    }
}
