package com.example.banking.service;

import com.example.banking.domain.AppUser;
import com.example.banking.dto.AuthResponse;
import com.example.banking.dto.LoginRequest;
import com.example.banking.dto.RegisterRequest;
import com.example.banking.exception.DuplicateResourceException;
import com.example.banking.repository.UserRepository;
import com.example.banking.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw new DuplicateResourceException("Email is already registered");
        }
        AppUser user = users.save(new AppUser(
                request.fullName().trim(), email, passwordEncoder.encode(request.password())));
        return tokenFor(user.getEmail());
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalize(request.email());
        // Throws BadCredentialsException on failure (mapped to 401 by GlobalExceptionHandler)
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));
        return tokenFor(email);
    }

    private AuthResponse tokenFor(String email) {
        return new AuthResponse(jwtService.generateToken(email), "Bearer", jwtService.getExpirationMs() / 1000);
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
