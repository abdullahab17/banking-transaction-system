package com.example.banking.service;

import com.example.banking.domain.Account;
import com.example.banking.domain.AppUser;
import com.example.banking.dto.AccountResponse;
import com.example.banking.dto.CreateAccountRequest;
import com.example.banking.exception.ResourceNotFoundException;
import com.example.banking.repository.AccountRepository;
import com.example.banking.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;

@Service
public class AccountService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accounts;
    private final UserRepository users;

    public AccountService(AccountRepository accounts, UserRepository users) {
        this.accounts = accounts;
        this.users = users;
    }

    @Transactional
    public AccountResponse create(String ownerEmail, CreateAccountRequest request) {
        AppUser owner = users.findByEmail(ownerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Account account = accounts.save(new Account(generateAccountNumber(), owner, request.currency()));
        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> list(String ownerEmail) {
        return accounts.findAllByOwnerEmail(ownerEmail).stream().map(AccountResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse get(String ownerEmail, Long accountId) {
        Account account = accounts.findById(accountId)
                .filter(a -> a.getOwner().getEmail().equals(ownerEmail))
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
        return AccountResponse.from(account);
    }

    /** Demo account numbers: German IBAN length (DE + 20 digits). Check digits are NOT computed. */
    private String generateAccountNumber() {
        String candidate;
        do {
            StringBuilder sb = new StringBuilder("DE");
            for (int i = 0; i < 20; i++) {
                sb.append(RANDOM.nextInt(10));
            }
            candidate = sb.toString();
        } while (accounts.existsByAccountNumber(candidate));
        return candidate;
    }
}
