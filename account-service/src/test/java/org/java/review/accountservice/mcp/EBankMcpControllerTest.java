package org.java.review.accountservice.mcp;

import jakarta.validation.Validation;
import org.java.review.accountservice.domain.AccountStatus;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.service.EbankServiceDefault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.mcp.annotation.method.tool.utils.McpJsonSchemaGenerator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EBankMcpControllerTest {

    @Mock
    private EbankServiceDefault accountService;

    @Test
    void toolSchemasKeepUpdateFieldsAndPaginationOptional() throws NoSuchMethodException {
        var json = new JsonMapper();
        var update = EBankMcpController.class.getMethod("updateAccount", String.class, AccountType.class, AccountStatus.class);
        var history = EBankMcpController.class.getMethod("getAccountTransactions", String.class, Integer.class, Integer.class);
        assertThat(json.readTree(McpJsonSchemaGenerator.generateForMethodInput(update)).get("required").toString())
                .isEqualTo("[\"accountId\"]");
        assertThat(json.readTree(McpJsonSchemaGenerator.generateForMethodInput(history)).get("required").toString())
                .isEqualTo("[\"accountId\"]");
    }

    @Test
    void rejectsInvalidInputsBeforeCallingTheService() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var tools = new EBankMcpController(accountService, factory.getValidator());

            assertThatIllegalArgumentException().isThrownBy(() -> tools.debit("account-1", BigDecimal.ZERO));
            assertThatIllegalArgumentException().isThrownBy(() -> tools.updateAccount("account-1", null, null));
            assertThatIllegalArgumentException().isThrownBy(() -> tools.getAccountTransactions("account-1", 0, 101));
            verifyNoInteractions(accountService);
        }
    }

    @Test
    void defaultsAccountListingToTheFirstPage() {
        when(accountService.getAccounts(0, 20)).thenReturn(Page.empty(PageRequest.of(0, 20)));
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var tools = new EBankMcpController(accountService, factory.getValidator());

            var result = tools.getAllAccounts(null, null);

            assertThat(result.page()).isZero();
            assertThat(result.size()).isEqualTo(20);
            assertThat(result.content()).isEmpty();
        }
    }
}
