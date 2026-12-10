package com.example.banking.service;

import com.example.banking.domain.Account;
import com.example.banking.domain.BankTransaction;
import com.example.banking.domain.TransactionType;
import com.example.banking.dto.AmountRequest;
import com.example.banking.dto.PageResponse;
import com.example.banking.dto.TransactionResponse;
import com.example.banking.dto.TransferRequest;
import com.example.banking.exception.BusinessRuleException;
import com.example.banking.exception.InsufficientFundsException;
import com.example.banking.exception.ResourceNotFoundException;
import com.example.banking.repository.AccountRepository;
import com.example.banking.repository.BankTransactionRepository;
import com.example.banking.risk.RiskAssessment;
import com.example.banking.risk.RiskContext;
import com.example.banking.risk.RiskLevel;
import com.example.banking.risk.RiskScoringEngine;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class TransactionService {

    private static final ZoneId BANK_ZONE = ZoneId.of("Europe/Berlin");

    private final AccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final RiskScoringEngine riskEngine;

    public TransactionService(AccountRepository accounts, BankTransactionRepository transactions,
                              RiskScoringEngine riskEngine) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.riskEngine = riskEngine;
    }

    @Transactional
    public TransactionResponse deposit(String email, Long accountId, AmountRequest request) {
        Account account = lockOwnedAccount(email, accountId);
        BigDecimal amount = normalize(request.amount());

        RiskAssessment risk = assess(account, TransactionType.DEPOSIT, amount);
        BankTransaction tx = new BankTransaction(TransactionType.DEPOSIT, amount, account.getCurrency(),
                null, account, request.description(), risk);
        if (risk.level() == RiskLevel.HIGH) {
            tx.block();
        } else {
            account.credit(amount);
        }
        return TransactionResponse.from(transactions.save(tx));
    }

    @Transactional
    public TransactionResponse withdraw(String email, Long accountId, AmountRequest request) {
        Account account = lockOwnedAccount(email, accountId);
        BigDecimal amount = normalize(request.amount());
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds");
        }

        RiskAssessment risk = assess(account, TransactionType.WITHDRAWAL, amount);
        BankTransaction tx = new BankTransaction(TransactionType.WITHDRAWAL, amount, account.getCurrency(),
                account, null, request.description(), risk);
        if (risk.level() == RiskLevel.HIGH) {
            tx.block();
        } else {
            account.debit(amount);
        }
        return TransactionResponse.from(transactions.save(tx));
    }

    @Transactional
    public TransactionResponse transfer(String email, TransferRequest request) {
        Long sourceId = request.sourceAccountId();
        Long targetId = accounts.findIdByAccountNumber(request.targetAccountNumber().trim())
                .orElseThrow(() -> new ResourceNotFoundException("Target account not found"));
        if (sourceId.equals(targetId)) {
            throw new BusinessRuleException("Source and target account must be different");
        }

        // Always lock in ascending id order: two opposite transfers can never deadlock.
        Account first = lockById(Math.min(sourceId, targetId));
        Account second = lockById(Math.max(sourceId, targetId));
        Account source = first.getId().equals(sourceId) ? first : second;
        Account target = source == first ? second : first;

        if (!source.getOwner().getEmail().equals(email)) {
            throw new ResourceNotFoundException("Account not found");
        }
        if (!source.getCurrency().equals(target.getCurrency())) {
            throw new BusinessRuleException("Cross-currency transfers are not supported");
        }
        BigDecimal amount = normalize(request.amount());
        if (source.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds");
        }

        RiskAssessment risk = assess(source, TransactionType.TRANSFER, amount);
        BankTransaction tx = new BankTransaction(TransactionType.TRANSFER, amount, source.getCurrency(),
                source, target, request.description(), risk);
        if (risk.level() == RiskLevel.HIGH) {
            tx.block();
        } else {
            source.debit(amount);
            target.credit(amount);
        }
        return TransactionResponse.from(transactions.save(tx));
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> history(String email, Long accountId, int page, int size) {
        accounts.findById(accountId)
                .filter(a -> a.getOwner().getEmail().equals(email))
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
        Page<BankTransaction> result = transactions.findByAccountId(accountId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return PageResponse.from(result.map(TransactionResponse::from));
    }

    // ------------------------------------------------------------------ helpers

    private RiskAssessment assess(Account account, TransactionType type, BigDecimal amount) {
        List<BigDecimal> recent = transactions.findRecentOutgoingAmounts(account.getId(), PageRequest.of(0, 50));
        long velocity = transactions.countSince(account.getId(), Instant.now().minus(10, ChronoUnit.MINUTES));
        return riskEngine.assess(new RiskContext(type, amount, account.getBalance(), recent, velocity,
                ZonedDateTime.now(BANK_ZONE)));
    }

    private Account lockById(Long id) {
        return accounts.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
    }

    private Account lockOwnedAccount(String email, Long accountId) {
        Account account = lockById(accountId);
        if (!account.getOwner().getEmail().equals(email)) {
            // 404 instead of 403: do not reveal that someone else's account exists
            throw new ResourceNotFoundException("Account not found");
        }
        return account;
    }

    private BigDecimal normalize(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }
}
