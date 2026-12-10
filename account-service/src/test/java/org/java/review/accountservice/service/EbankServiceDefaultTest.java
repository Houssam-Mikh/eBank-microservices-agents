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
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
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
    @CsvSource({"0.0, CURRENT_ACCOUNT, MAD, 1", "125.50, SAVING_ACCOUNT, EUR, 2"})
    void savesNewAccountAndRecordsInitialCredit(double initialBalance, AccountType type, String currency, Long customerId) {
        when(accountRepository.save(any(Account.class))).thenAnswer(returnsFirstArg());

        Account account = service.saveNewAccount(initialBalance, type, currency, customerId);

        verify(accountRepository).save(account);
        assertThat(account.getId()).isNotBlank();
        assertThat(account.getCreatedAt()).isNotNull();
        assertThat(account.getBalance()).isEqualTo(initialBalance);
        assertThat(account.getType()).isEqualTo(type);
        assertThat(account.getStatus()).isEqualTo(AccountStatus.CREATED);
        assertThat(account.getCurrency()).isEqualTo(currency);
        assertThat(account.getCustomerId()).isEqualTo(customerId);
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
        AccountTransaction savedTransaction = AccountTransaction.builder().id(1L).build();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);
        when(transactionRepository.save(any(AccountTransaction.class))).thenReturn(savedTransaction);

        AccountTransaction result = service.credit(ACCOUNT_ID, 25.50);

        assertThat(account.getBalance()).isEqualTo(125.50);
        verify(accountRepository).save(account);
        assertRecordedTransaction(account, 25.50, TransactionType.CREDIT);
        assertThat(result).isSameAs(savedTransaction);
    }

    @Test
    void rejectsNegativeCreditBeforeAccessingRepositories() {
        assertThrows(InvalidAmountException.class, () -> service.credit(ACCOUNT_ID, -1.0));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsCreditForUnknownAccountWithoutPersistingChanges() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.credit(ACCOUNT_ID, 25.50));

        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @ParameterizedTest
    @CsvSource({"25.50, 74.50", "100.0, 0.0"})
    void debitsBalanceAndReturnsPersistedTransaction(double amount, double remainingBalance) {
        Account account = Account.builder().id(ACCOUNT_ID).balance(100.0).build();
        AccountTransaction savedTransaction = AccountTransaction.builder().id(1L).build();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);
        when(transactionRepository.save(any(AccountTransaction.class))).thenReturn(savedTransaction);

        AccountTransaction result = service.debit(ACCOUNT_ID, amount);

        assertThat(account.getBalance()).isEqualTo(remainingBalance);
        verify(accountRepository).save(account);
        assertRecordedTransaction(account, amount, TransactionType.DEBIT);
        assertThat(result).isSameAs(savedTransaction);
    }

    @Test
    void rejectsNegativeDebitBeforeAccessingRepositories() {
        assertThrows(InvalidAmountException.class, () -> service.debit(ACCOUNT_ID, -1.0));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsDebitForUnknownAccountWithoutPersistingChanges() {
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.debit(ACCOUNT_ID, 25.50));

        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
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

        assertThat(service.getAllAccounts()).containsExactlyInAnyOrder(first, second);
    }

    @Test
    void returnsEmptyListWhenNoAccountsExist() {
        when(accountRepository.findAll()).thenReturn(List.of());

        assertThat(service.getAllAccounts()).isEmpty();
        verify(accountRepository).findAll();
    }

    private void assertRecordedTransaction(Account account, double amount, TransactionType type) {
        ArgumentCaptor<AccountTransaction> captor = ArgumentCaptor.forClass(AccountTransaction.class);
        verify(transactionRepository).save(captor.capture());

        AccountTransaction transaction = captor.getValue();
        assertThat(transaction.getAccount()).isSameAs(account);
        assertThat(transaction.getAmount()).isEqualTo(amount);
        assertThat(transaction.getType()).isEqualTo(type);
        assertThat(transaction.getDateTime()).isNotNull();
    }
}
