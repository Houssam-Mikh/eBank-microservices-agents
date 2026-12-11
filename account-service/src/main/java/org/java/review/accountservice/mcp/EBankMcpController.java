package org.java.review.accountservice.mcp;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.java.review.accountservice.domain.AccountStatus;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.dto.AccountMovementRequest;
import org.java.review.accountservice.dto.AccountPageResponse;
import org.java.review.accountservice.dto.AccountResponse;
import org.java.review.accountservice.dto.AccountTransactionResponse;
import org.java.review.accountservice.dto.CreateAccountRequest;
import org.java.review.accountservice.dto.PaginationRequest;
import org.java.review.accountservice.dto.TransactionHistoryResponse;
import org.java.review.accountservice.dto.UpdateAccountRequest;
import org.java.review.accountservice.service.EbankServiceDefault;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.stream.Collectors;

@Component
@Profile("mcp-local")
@RequiredArgsConstructor
public class EBankMcpController {

    private final EbankServiceDefault accountService;
    private final Validator validator;

    @McpTool(name = "create_account", description = "Create an account and record its opening credit.",
            generateOutputSchema = true, annotations = @McpTool.McpAnnotations(destructiveHint = false))
    public AccountResponse saveNewAccount(
            @McpToolParam(description = "Nonnegative opening balance", required = true) BigDecimal initialBalance,
            @McpToolParam(description = "Account type", required = true) AccountType type,
            @McpToolParam(description = "Account currency", required = true) String currency,
            @McpToolParam(description = "Positive customer ID", required = true) Long customerId) {
        validate(new CreateAccountRequest(initialBalance, type, currency, customerId));
        return AccountResponse.from(accountService.saveNewAccount(initialBalance.doubleValue(), type, currency, customerId));
    }

    @McpTool(name = "credit_account", description = "Credit an activated account and record the movement.",
            generateOutputSchema = true, annotations = @McpTool.McpAnnotations(destructiveHint = false))
    public AccountTransactionResponse credit(
            @McpToolParam(description = "Account ID", required = true) String accountId,
            @McpToolParam(description = "Positive amount in the account currency", required = true) BigDecimal amount) {
        validate(new AccountMovementRequest(accountId, amount));
        return AccountTransactionResponse.from(accountService.credit(accountId, amount.doubleValue()));
    }

    @McpTool(name = "debit_account", description = "Debit an activated account that has sufficient funds.",
            generateOutputSchema = true, annotations = @McpTool.McpAnnotations(destructiveHint = true))
    public AccountTransactionResponse debit(
            @McpToolParam(description = "Account ID", required = true) String accountId,
            @McpToolParam(description = "Positive amount in the account currency", required = true) BigDecimal amount) {
        validate(new AccountMovementRequest(accountId, amount));
        return AccountTransactionResponse.from(accountService.debit(accountId, amount.doubleValue()));
    }

    @McpTool(name = "update_account", description = "Update the type or status of an open account. Supply at least one.",
            generateOutputSchema = true, annotations = @McpTool.McpAnnotations(destructiveHint = true))
    public AccountResponse updateAccount(
            @McpToolParam(description = "Account ID", required = true) String accountId,
            @McpToolParam(description = "New account type", required = false) AccountType type,
            @McpToolParam(description = "New status. Use close_account to close an account.", required = false) AccountStatus status) {
        validateAccountId(accountId);
        if (!new UpdateAccountRequest(type, status).hasChanges()) {
            throw new IllegalArgumentException("Provide at least one of type or status");
        }
        return AccountResponse.from(accountService.updateAccount(accountId, type, status));
    }

    @McpTool(name = "close_account", description = "Close a zero-balance account and retain its transaction history.",
            annotations = @McpTool.McpAnnotations(destructiveHint = true))
    public String deleteAccount(@McpToolParam(description = "Account ID", required = true) String accountId) {
        validateAccountId(accountId);
        accountService.deleteAccount(accountId);
        return "Account " + accountId + " closed";
    }

    @McpTool(name = "get_account", description = "Look up an open account by its ID.",
            generateOutputSchema = true, annotations = @McpTool.McpAnnotations(readOnlyHint = true))
    public AccountResponse getAccountById(@McpToolParam(description = "Account ID", required = true) String accountId) {
        validateAccountId(accountId);
        return AccountResponse.from(accountService.getAccountById(accountId));
    }

    @McpTool(name = "get_account_transactions", description = "Get a page of transactions for an open account, newest first.",
            generateOutputSchema = true, annotations = @McpTool.McpAnnotations(readOnlyHint = true))
    public TransactionHistoryResponse getAccountTransactions(
            @McpToolParam(description = "Account ID", required = true) String accountId,
            @McpToolParam(description = "Zero-based page number, default 0", required = false) Integer page,
            @McpToolParam(description = "Page size from 1 to 100, default 20", required = false) Integer size) {
        validateAccountId(accountId);
        PaginationRequest pagination = new PaginationRequest(page, size);
        validate(pagination);
        return TransactionHistoryResponse.from(
                accountService.getAccountTransactions(accountId, pagination.page(), pagination.size()));
    }

    @McpTool(name = "list_accounts", description = "Get a page of open accounts, newest first.",
            generateOutputSchema = true, annotations = @McpTool.McpAnnotations(readOnlyHint = true))
    public AccountPageResponse getAllAccounts(
            @McpToolParam(description = "Zero-based page number, default 0", required = false) Integer page,
            @McpToolParam(description = "Page size from 1 to 100, default 20", required = false) Integer size) {
        PaginationRequest pagination = new PaginationRequest(page, size);
        validate(pagination);
        return AccountPageResponse.from(accountService.getAccounts(pagination.page(), pagination.size()));
    }

    private void validate(Object request) {
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining(", "));
            throw new IllegalArgumentException(message);
        }
    }

    private void validateAccountId(String accountId) {
        if (accountId == null || accountId.isBlank()) {
            throw new IllegalArgumentException("accountId must not be blank");
        }
    }
}
