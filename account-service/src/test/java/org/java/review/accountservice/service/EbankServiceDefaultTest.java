package org.java.review.accountservice.service;

import org.java.review.accountservice.domain.Account;
import org.java.review.accountservice.domain.AccountStatus;
import org.java.review.accountservice.domain.AccountTransaction;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.domain.TransactionType;
import org.java.review.accountservice.exceptions.AccountNotActiveException;
import org.java.review.accountservice.exceptions.AccountNotFoundException;
import org.java.review.accountservice.exceptions.AccountStateConflictException;
import org.java.review.accountservice.exceptions.BalanceNotSufficientException;
import org.java.review.accountservice.exceptions.InvalidAccountStatusException;
import org.java.review.accountservice.exceptions.InvalidAmountException;
import org.java.review.accountservice.repository.AccountRepository;
import org.java.review.accountservice.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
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

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsInvalidInitialBalanceBeforeAccessingRepositories(double amount) {
        assertThrows(InvalidAmountException.class,
                () -> service.saveNewAccount(amount, AccountType.SAVING_ACCOUNT, "MAD", 1L));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void creditsBalanceAndReturnsPersistedTransaction() {
        Account account = Account.builder().id(ACCOUNT_ID).status(AccountStatus.ACTIVATED).balance(100.0).build();
        AccountTransaction savedTransaction = AccountTransaction.builder().id(1L).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);
        when(transactionRepository.save(any(AccountTransaction.class))).thenReturn(savedTransaction);

        AccountTransaction result = service.credit(ACCOUNT_ID, 25.50);

        assertThat(account.getBalance()).isEqualTo(125.50);
        verify(accountRepository).save(account);
        assertRecordedTransaction(account, 25.50, TransactionType.CREDIT);
        assertThat(result).isSameAs(savedTransaction);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsInvalidCreditBeforeAccessingRepositories(double amount) {
        assertThrows(InvalidAmountException.class, () -> service.credit(ACCOUNT_ID, amount));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsCreditForUnknownAccountWithoutPersistingChanges() {
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.credit(ACCOUNT_ID, 25.50));

        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @ParameterizedTest
    @EnumSource(value = AccountStatus.class, names = "ACTIVATED", mode = EnumSource.Mode.EXCLUDE)
    void rejectsCreditWhenAccountIsNotActivated(AccountStatus status) {
        Account account = Account.builder().id(ACCOUNT_ID).status(status).balance(100.0).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThrows(AccountNotActiveException.class, () -> service.credit(ACCOUNT_ID, 25.50));

        assertThat(account.getBalance()).isEqualTo(100.0);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @ParameterizedTest
    @CsvSource({"25.50, 74.50", "100.0, 0.0"})
    void debitsBalanceAndReturnsPersistedTransaction(double amount, double remainingBalance) {
        Account account = Account.builder().id(ACCOUNT_ID).status(AccountStatus.ACTIVATED).balance(100.0).build();
        AccountTransaction savedTransaction = AccountTransaction.builder().id(1L).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);
        when(transactionRepository.save(any(AccountTransaction.class))).thenReturn(savedTransaction);

        AccountTransaction result = service.debit(ACCOUNT_ID, amount);

        assertThat(account.getBalance()).isEqualTo(remainingBalance);
        verify(accountRepository).save(account);
        assertRecordedTransaction(account, amount, TransactionType.DEBIT);
        assertThat(result).isSameAs(savedTransaction);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsInvalidDebitBeforeAccessingRepositories(double amount) {
        assertThrows(InvalidAmountException.class, () -> service.debit(ACCOUNT_ID, amount));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void rejectsDebitForUnknownAccountWithoutPersistingChanges() {
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.debit(ACCOUNT_ID, 25.50));

        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @ParameterizedTest
    @EnumSource(value = AccountStatus.class, names = "ACTIVATED", mode = EnumSource.Mode.EXCLUDE)
    void rejectsDebitWhenAccountIsNotActivated(AccountStatus status) {
        Account account = Account.builder().id(ACCOUNT_ID).status(status).balance(100.0).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThrows(AccountNotActiveException.class, () -> service.debit(ACCOUNT_ID, 25.50));

        assertThat(account.getBalance()).isEqualTo(100.0);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsDebitExceedingBalanceWithoutPersistingChanges() {
        Account account = Account.builder().id(ACCOUNT_ID).status(AccountStatus.ACTIVATED).balance(100.0).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThrows(BalanceNotSufficientException.class, () -> service.debit(ACCOUNT_ID, 101.0));

        assertThat(account.getBalance()).isEqualTo(100.0);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @ParameterizedTest
    @CsvSource({
            "CURRENT_ACCOUNT, ACTIVATED, CURRENT_ACCOUNT, ACTIVATED",
            "CURRENT_ACCOUNT,          , CURRENT_ACCOUNT, CREATED",
            "               , ACTIVATED, SAVING_ACCOUNT, ACTIVATED"
    })
    void updatesOnlyProvidedAccountFields(AccountType type, AccountStatus status,
                                          AccountType expectedType, AccountStatus expectedStatus) {
        LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 10, 0);
        Account account = Account.builder()
                .id(ACCOUNT_ID).type(AccountType.SAVING_ACCOUNT).status(AccountStatus.CREATED)
                .balance(125.50).currency("MAD").customerId(1L).createdAt(createdAt).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);

        Account updated = service.updateAccount(ACCOUNT_ID, type, status);

        verify(accountRepository).save(account);
        assertThat(updated.getType()).isEqualTo(expectedType);
        assertThat(updated.getStatus()).isEqualTo(expectedStatus);
        assertThat(updated.getId()).isEqualTo(ACCOUNT_ID);
        assertThat(updated.getBalance()).isEqualTo(125.50);
        assertThat(updated.getCurrency()).isEqualTo("MAD");
        assertThat(updated.getCustomerId()).isEqualTo(1L);
        assertThat(updated.getCreatedAt()).isEqualTo(createdAt);
        assertThat(updated.getClosedAt()).isNull();
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsSettingDeletedStatusThroughUpdate() {
        assertThrows(InvalidAccountStatusException.class,
                () -> service.updateAccount(ACCOUNT_ID, null, AccountStatus.DELETED));

        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @ParameterizedTest
    @CsvSource({"CREATED, ACTIVATED", "ACTIVATED, BLOCKED", "BLOCKED, ACTIVATED",
            "CREATED, CREATED", "ACTIVATED, ACTIVATED", "BLOCKED, BLOCKED"})
    void permitsSupportedStatusChanges(AccountStatus current, AccountStatus target) {
        Account account = Account.builder().id(ACCOUNT_ID).status(current).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);

        assertThat(service.updateAccount(ACCOUNT_ID, null, target).getStatus()).isEqualTo(target);
        verify(accountRepository).save(account);
    }

    @ParameterizedTest
    @CsvSource({"CREATED, BLOCKED", "ACTIVATED, CREATED", "BLOCKED, CREATED"})
    void rejectsUnsupportedStatusChangesBeforeModifyingAnyFields(AccountStatus current, AccountStatus target) {
        Account account = Account.builder().id(ACCOUNT_ID).status(current).type(AccountType.CURRENT_ACCOUNT).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThrows(AccountStateConflictException.class,
                () -> service.updateAccount(ACCOUNT_ID, AccountType.SAVING_ACCOUNT, target));

        assertThat(account.getStatus()).isEqualTo(current);
        assertThat(account.getType()).isEqualTo(AccountType.CURRENT_ACCOUNT);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void closesAccountAndPreservesItsBalanceAndTransactions() {
        Account account = Account.builder().id(ACCOUNT_ID).customerId(1L)
                .status(AccountStatus.ACTIVATED).balance(0.0).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.countByCustomerIdAndClosedAtIsNull(1L)).thenReturn(2L);

        service.deleteAccount(ACCOUNT_ID);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.DELETED);
        assertThat(account.getClosedAt()).isNotNull();
        assertThat(account.getBalance()).isZero();
        verify(accountRepository).findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID);
        verify(accountRepository).lockCustomerAccounts(1L);
        verify(accountRepository).countByCustomerIdAndClosedAtIsNull(1L);
        verify(accountRepository).save(account);
        verifyNoMoreInteractions(accountRepository);
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsClosingTheLastOpenAccount() {
        Account account = Account.builder().id(ACCOUNT_ID).customerId(1L)
                .status(AccountStatus.ACTIVATED).balance(0.0).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(accountRepository.countByCustomerIdAndClosedAtIsNull(1L)).thenReturn(1L);

        assertThrows(AccountStateConflictException.class, () -> service.deleteAccount(ACCOUNT_ID));
        assertThat(account.getClosedAt()).isNull();
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void rejectsCreatingOrChangingToAnOccupiedAccountType() {
        when(accountRepository.existsByCustomerIdAndTypeAndClosedAtIsNull(1L, AccountType.SAVING_ACCOUNT))
                .thenReturn(true);
        Account account = Account.builder().id(ACCOUNT_ID).customerId(1L)
                .type(AccountType.CURRENT_ACCOUNT).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThrows(AccountStateConflictException.class,
                () -> service.saveNewAccount(0, AccountType.SAVING_ACCOUNT, "MAD", 1L));
        assertThrows(AccountStateConflictException.class,
                () -> service.updateAccount(ACCOUNT_ID, AccountType.SAVING_ACCOUNT, null));
        assertThat(account.getType()).isEqualTo(AccountType.CURRENT_ACCOUNT);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rejectsDeletingFundedAccountAndLeavesItOpen() {
        Account account = Account.builder().id(ACCOUNT_ID).status(AccountStatus.ACTIVATED).balance(125.50).build();
        when(accountRepository.findForUpdateByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThrows(AccountStateConflictException.class, () -> service.deleteAccount(ACCOUNT_ID));

        assertThat(account.getClosedAt()).isNull();
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVATED);
        assertThat(account.getBalance()).isEqualTo(125.50);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void findsAccountById() {
        Account account = Account.builder().id(ACCOUNT_ID).build();
        when(accountRepository.findByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));

        assertThat(service.getAccountById(ACCOUNT_ID)).isSameAs(account);
    }

    @Test
    void throwsWhenAccountDoesNotExist() {
        when(accountRepository.findByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.getAccountById(ACCOUNT_ID));
    }

    @Test
    void requestsTransactionPageOrderedByDateAndIdDescending() {
        Account account = Account.builder().id(ACCOUNT_ID).build();
        PageRequest request = PageRequest.of(1, 2, Sort.Direction.DESC, "dateTime", "id");
        Page<AccountTransaction> page = new PageImpl<>(List.of(AccountTransaction.builder().id(1L).build()), request, 3);
        when(accountRepository.findByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(transactionRepository.findByAccountId(ACCOUNT_ID, request)).thenReturn(page);

        assertThat(service.getAccountTransactions(ACCOUNT_ID, 1, 2)).isSameAs(page);
    }

    @Test
    void rejectsTransactionHistoryForMissingOrClosedAccount() {
        when(accountRepository.findByIdAndClosedAtIsNull(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.getAccountTransactions(ACCOUNT_ID, 0, 20));

        verifyNoInteractions(transactionRepository);
    }

    @Test
    void listsOpenAccounts() {
        Account first = Account.builder().id(ACCOUNT_ID).build();
        Account second = Account.builder().id("account-2").build();
        when(accountRepository.findAllByClosedAtIsNull()).thenReturn(List.of(first, second));

        assertThat(service.getAllAccounts()).containsExactlyInAnyOrder(first, second);
    }

    @Test
    void returnsEmptyListWhenNoAccountsExist() {
        when(accountRepository.findAllByClosedAtIsNull()).thenReturn(List.of());

        assertThat(service.getAllAccounts()).isEmpty();
        verify(accountRepository).findAllByClosedAtIsNull();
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
