package org.java.review.accountservice.repository;

import jakarta.persistence.LockModeType;
import org.java.review.accountservice.domain.AccountType;
import org.java.review.accountservice.domain.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, String> {

    Optional<Account> findByIdAndClosedAtIsNull(String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Account> findForUpdateByIdAndClosedAtIsNull(String id);

    List<Account> findAllByClosedAtIsNull();

    List<Account> findAllByCustomerIdAndClosedAtIsNullOrderByCreatedAtAscIdAsc(Long customerId);

    boolean existsByCustomerIdAndTypeAndClosedAtIsNull(Long customerId, AccountType type);

    long countByCustomerIdAndClosedAtIsNull(Long customerId);

    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(:customerId)", nativeQuery = true)
    int lockCustomerAccounts(@Param("customerId") Long customerId);
}
