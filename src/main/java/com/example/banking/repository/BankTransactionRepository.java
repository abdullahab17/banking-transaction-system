package com.example.banking.repository;

import com.example.banking.domain.BankTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface BankTransactionRepository extends JpaRepository<BankTransaction, Long> {

    @Query("select t from BankTransaction t where t.sourceAccount.id = :accountId or t.targetAccount.id = :accountId")
    Page<BankTransaction> findByAccountId(@Param("accountId") Long accountId, Pageable pageable);

    @Query("select t.amount from BankTransaction t "
            + "where t.sourceAccount.id = :accountId "
            + "and t.status = com.example.banking.domain.TransactionStatus.COMPLETED "
            + "order by t.createdAt desc")
    List<BigDecimal> findRecentOutgoingAmounts(@Param("accountId") Long accountId, Pageable pageable);

    @Query("select count(t) from BankTransaction t "
            + "where (t.sourceAccount.id = :accountId or t.targetAccount.id = :accountId) "
            + "and t.createdAt >= :since")
    long countSince(@Param("accountId") Long accountId, @Param("since") Instant since);
}
