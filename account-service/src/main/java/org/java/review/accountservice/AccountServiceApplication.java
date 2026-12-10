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

}
