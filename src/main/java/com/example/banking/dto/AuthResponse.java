package com.example.banking.dto;

public record AuthResponse(String token, String tokenType, long expiresInSeconds) {
}
