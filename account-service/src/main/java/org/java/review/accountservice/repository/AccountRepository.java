package org.java.review.accountservice.repository;

import jakarta.persistence.LockModeType;
import org.java.review.accountservice.domain.Account;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, String> {

    Optional<Account> findByIdAndClosedAtIsNull(String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Account> findForUpdateByIdAndClosedAtIsNull(String id);

    List<Account> findAllByClosedAtIsNull();

    Page<Account> findAllByClosedAtIsNull(Pageable pageable);
}
