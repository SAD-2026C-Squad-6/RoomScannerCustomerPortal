package com.roomscanner.cp.account.dto;

import com.roomscanner.cp.account.dto.AccountRequests.*;
import java.net.URI;
import java.time.*;
import java.util.UUID;

public final class GoogleData {
    private GoogleData() {}

    public enum Purpose { LOGIN, REGISTER }
    public record Start(URI destination, String binding) {}
    public record Callback(URI destination) {}
    public record State(String verifier, String nonce, String redirectUri, Instant createdAt) {}
    public record Identity(String subject, String email, boolean verified) {}
    public record Ticket(String subject, String email, Instant createdAt) {}
    public record Exchange(String ticket) {}
    public record Signup(String ticket, Phone phone, String countryOfResidence, LocalDate birthday) {}
    public record Registered(UUID customerId, Session session) {}
    public record SignupResult(UUID customerId, String status, String authMethod, String accessToken,
                               String tokenType, long expiresIn, String role) {}
}
