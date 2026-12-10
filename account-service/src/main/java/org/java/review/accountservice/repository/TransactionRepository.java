package org.java.review.accountservice.repository;

import org.java.review.accountservice.domain.AccountTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;


public interface TransactionRepository extends JpaRepository<AccountTransaction, Long> {
    List<AccountTransaction> findByAccountId(String accountId);

    Page<AccountTransaction> findByAccountId(String accountId, Pageable pageable);
}
