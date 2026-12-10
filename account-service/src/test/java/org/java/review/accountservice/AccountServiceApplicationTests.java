package org.java.review.accountservice;

import org.java.review.accountservice.service.EbankServiceDefault;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
class AccountServiceApplicationTests {

    @MockitoBean
    private EbankServiceDefault accountService;

    @Test
    void contextLoads() {
    }

    @Test
    void groupsAccountEndpointsUnderAccountsControllerTag(@Autowired WebApplicationContext context) throws Exception {
        MockMvcBuilders.webAppContextSetup(context).build()
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/accounts'].get.tags[0]").value("accounts controller"))
                .andExpect(jsonPath("$.paths['/accounts/save'].post.tags[0]").value("accounts controller"));
    }

}
