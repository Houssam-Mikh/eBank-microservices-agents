package org.java.review.accountservice;

import org.java.review.accountservice.domain.Account;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.service.EbankServiceDefault;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class AccountServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AccountServiceApplication.class, args);
    }

    @Bean
    CommandLineRunner commandLineRunner(EbankServiceDefault ebankService){

        return args -> {
          ebankService.saveNewAccount(
                  65000,
                  AccountType.CURRENT_ACCOUNT,
                  "MAD",
                  1L
          );
            ebankService.saveNewAccount(
                    12000,
                    AccountType.SAVING_ACCOUNT,
                    "MAD",
                    2L
            );
            ebankService.saveNewAccount(
                    3000,
                    AccountType.CURRENT_ACCOUNT,
                    "MAD",
                    3L
            );


            for (Account account : ebankService.getAllAccounts()) {
                for (int i = 0; i < 5 ; i++) {
                    ebankService.credit(
                            account.getId(),
                            500+ Math.random() * 230000
                    );
                    ebankService.debit(
                            account.getId(),
                            500 + Math.random() * 10000
                    );
                }
            }
        };
    }

}
