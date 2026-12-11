package org.java.review.accountservice.rest;

import org.java.review.accountservice.domain.Account;
import org.java.review.accountservice.domain.AccountStatus;
import org.java.review.accountservice.domain.AccountTransaction;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.domain.TransactionType;
import org.java.review.accountservice.exceptions.AccountNotActiveException;
import org.java.review.accountservice.exceptions.AccountNotFoundException;
import org.java.review.accountservice.exceptions.AccountStateConflictException;
import org.java.review.accountservice.exceptions.InvalidAccountStatusException;
import org.java.review.accountservice.exceptions.InvalidAmountException;
import org.java.review.accountservice.service.EbankServiceDefault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class EBankRestControllerTest {

    private static final String ACCOUNT_ID = "account-1";

    @Mock
    private EbankServiceDefault service;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new EBankRestController(service)).build();
    }

    @Test
    void bindsSaveParametersAndReturnsAccountJson() throws Exception {
        when(service.saveNewAccount(125.50, AccountType.SAVING_ACCOUNT, "MAD", 1L))
                .thenReturn(sampleAccount());

        mvc.perform(post("/accounts/save")
                        .param("initialBalance", "125.50")
                        .param("type", "SAVING_ACCOUNT")
                        .param("currency", "MAD")
                        .param("customerId", "1"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(ACCOUNT_ID))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.balance").value(125.50))
                .andExpect(jsonPath("$.type").value("SAVING_ACCOUNT"))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.currency").value("MAD"))
                .andExpect(jsonPath("$.customerId").value(1))
                .andExpect(jsonPath("$.closedAt").doesNotHaveJsonPath());
    }

    @Test
    void bindsCreditParametersAndReturnsTransactionJson() throws Exception {
        AccountTransaction credit = AccountTransaction.builder()
                .id(10L)
                .dateTime(LocalDateTime.of(2026, 1, 1, 12, 0))
                .account(sampleAccount())
                .type(TransactionType.CREDIT)
                .amount(25.50)
                .build();
        when(service.credit(ACCOUNT_ID, 25.50)).thenReturn(credit);

        mvc.perform(post("/accounts/credit").param("accountId", ACCOUNT_ID).param("amount", "25.50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.dateTime").exists())
                .andExpect(jsonPath("$.type").value("CREDIT"))
                .andExpect(jsonPath("$.amount").value(25.50))
                .andExpect(jsonPath("$.account.id").value(ACCOUNT_ID))
                .andExpect(jsonPath("$.account.balance").value(125.50))
                .andExpect(jsonPath("$.account.closedAt").doesNotHaveJsonPath());
    }

    @Test
    void bindsDebitParametersAndReturnsTransactionJson() throws Exception {
        AccountTransaction debit = AccountTransaction.builder()
                .id(11L)
                .account(sampleAccount())
                .type(TransactionType.DEBIT)
                .amount(10.0)
                .build();
        when(service.debit(ACCOUNT_ID, 10.0)).thenReturn(debit);

        mvc.perform(post("/accounts/debit").param("accountId", ACCOUNT_ID).param("amount", "10.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.type").value("DEBIT"))
                .andExpect(jsonPath("$.amount").value(10.0))
                .andExpect(jsonPath("$.account.id").value(ACCOUNT_ID));
    }

    @Test
    void bindsAccountIdAndReturnsAccountJson() throws Exception {
        when(service.getAccountById(ACCOUNT_ID)).thenReturn(sampleAccount());

        mvc.perform(get("/accounts/{accountId}", ACCOUNT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ACCOUNT_ID))
                .andExpect(jsonPath("$.balance").value(125.50));
    }

    @Test
    void returnsConflictWhenCreditRequiresAnActivatedAccount() throws Exception {
        when(service.credit(ACCOUNT_ID, 25.50)).thenThrow(new AccountNotActiveException());

        mvc.perform(post("/accounts/credit").param("accountId", ACCOUNT_ID).param("amount", "25.50"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorMessage").value("Account must be activated before it can be credited or debited"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-1", "NaN", "Infinity", "-Infinity"})
    void rejectsInvalidDebitAmountBeforeCallingService(String amount) throws Exception {
        mvc.perform(post("/accounts/debit").param("accountId", ACCOUNT_ID).param("amount", amount))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMessage").exists());

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/accounts/credit", "/accounts/debit"})
    void rejectsMissingAccountId(String path) throws Exception {
        mvc.perform(post(path).param("amount", "1.00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMessage").value("accountId must not be blank"));

        verifyNoInteractions(service);
    }

    @Test
    void rejectsMissingDebitAmount() throws Exception {
        mvc.perform(post("/accounts/debit").param("accountId", ACCOUNT_ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMessage").value("amount must not be null"));

        verifyNoInteractions(service);
    }

    @Test
    void returnsBadRequestWhenDecimalIsOutsideSupportedAmountRange() throws Exception {
        when(service.debit(ACCOUNT_ID, Double.POSITIVE_INFINITY)).thenThrow(
                new InvalidAmountException("Amount must be finite and greater than zero"));

        mvc.perform(post("/accounts/debit").param("accountId", ACCOUNT_ID).param("amount", "1e309"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidAccountCreationBeforeCallingService() throws Exception {
        mvc.perform(post("/accounts/save").param("initialBalance", "-1").param("type", "CURRENT_ACCOUNT")
                        .param("currency", "MAD").param("customerId", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMessage").exists());

        verifyNoInteractions(service);
    }

    @Test
    void returnsAccountsAsJsonArray() throws Exception {
        Account second = Account.builder().id("account-2").build();
        when(service.getAllAccounts()).thenReturn(List.of(sampleAccount(), second));

        mvc.perform(get("/accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(ACCOUNT_ID))
                .andExpect(jsonPath("$[1].id").value("account-2"));
    }

    @Test
    void filtersAccountsByCustomerId() throws Exception {
        when(service.getAccountsByCustomerId(42L)).thenReturn(List.of(sampleAccount()));

        mvc.perform(get("/accounts").param("customerId", "42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ACCOUNT_ID));
        verify(service).getAccountsByCustomerId(42L);
    }

    @Test
    void rejectsMalformedCustomerFilters() throws Exception {
        for (String customerId : List.of("", "0", "-1", "abc", "9223372036854775808")) {
            mvc.perform(get("/accounts").param("customerId", customerId))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test
    void returnsTransactionHistoryAndPaginationMetadata() throws Exception {
        AccountTransaction debit = AccountTransaction.builder().id(5L).type(TransactionType.DEBIT)
                .amount(25.0).account(sampleAccount()).build();
        when(service.getAccountTransactions(ACCOUNT_ID, 1, 2))
                .thenReturn(new PageImpl<>(List.of(debit), PageRequest.of(1, 2), 3));

        mvc.perform(get("/accounts/{accountId}/transactions", ACCOUNT_ID).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(5))
                .andExpect(jsonPath("$.content[0].type").value("DEBIT"))
                .andExpect(jsonPath("$.content[0].amount").value(25.0));
    }

    @Test
    void usesDefaultPaginationWhenParametersAreMissing() throws Exception {
        when(service.getAccountTransactions(ACCOUNT_ID, 0, 20)).thenReturn(Page.empty(PageRequest.of(0, 20)));

        mvc.perform(get("/accounts/{accountId}/transactions", ACCOUNT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"page,-1", "page,abc", "page,2147483647", "size,0", "size,101"})
    void rejectsInvalidTransactionHistoryPagination(String name, String value) throws Exception {
        mvc.perform(get("/accounts/{accountId}/transactions", ACCOUNT_ID).param(name, value))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void returnsNotFoundForTransactionHistoryOfMissingOrClosedAccount() throws Exception {
        when(service.getAccountTransactions(ACCOUNT_ID, 0, 20)).thenThrow(new AccountNotFoundException("AccountNotFound"));

        mvc.perform(get("/accounts/{accountId}/transactions", ACCOUNT_ID)).andExpect(status().isNotFound());
    }

    @Test
    void bindsPatchBodyAndReturnsUpdatedAccount() throws Exception {
        Account account = sampleAccount();
        account.setStatus(AccountStatus.ACTIVATED);
        when(service.updateAccount(ACCOUNT_ID, null, AccountStatus.ACTIVATED)).thenReturn(account);

        mvc.perform(patch("/accounts/{accountId}", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "ACTIVATED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ACCOUNT_ID))
                .andExpect(jsonPath("$.status").value("ACTIVATED"))
                .andExpect(jsonPath("$.closedAt").doesNotHaveJsonPath());
    }

    @Test
    void rejectsDeletedStatusInPatch() throws Exception {
        when(service.updateAccount(ACCOUNT_ID, null, AccountStatus.DELETED))
                .thenThrow(new InvalidAccountStatusException("Use DELETE to close an account"));

        mvc.perform(patch("/accounts/{accountId}", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "DELETED"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMessage").value("Use DELETE to close an account"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"type\":null,\"status\":null}"})
    void rejectsPatchWithoutUpdatableFields(String body) throws Exception {
        mvc.perform(patch("/accounts/{accountId}", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMessage").value("Provide at least one of type or status"));

        verifyNoInteractions(service);
    }

    @Test
    void rejectsMalformedPatchBody() throws Exception {
        mvc.perform(patch("/accounts/{accountId}", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void closesAccountAndReturnsNoContent() throws Exception {
        mvc.perform(delete("/accounts/{accountId}", ACCOUNT_ID))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(service).deleteAccount(ACCOUNT_ID);
    }

    @Test
    void returnsConflictForDeletionOfFundedAccount() throws Exception {
        doThrow(new AccountStateConflictException("Account balance must be zero before deletion"))
                .when(service).deleteAccount(ACCOUNT_ID);

        mvc.perform(delete("/accounts/{accountId}", ACCOUNT_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorMessage").value("Account balance must be zero before deletion"));
    }

    @Test
    void returnsNotFoundWhenAccountCannotBeDeleted() throws Exception {
        doThrow(new AccountNotFoundException("AccountNotFound")).when(service).deleteAccount(ACCOUNT_ID);

        mvc.perform(delete("/accounts/{accountId}", ACCOUNT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorMessage").value("AccountNotFound"));
    }

    private Account sampleAccount() {
        return Account.builder()
                .id(ACCOUNT_ID)
                .createdAt(LocalDateTime.of(2026, 1, 1, 10, 0))
                .balance(125.50)
                .type(AccountType.SAVING_ACCOUNT)
                .status(AccountStatus.CREATED)
                .currency("MAD")
                .customerId(1L)
                .build();
    }
}
