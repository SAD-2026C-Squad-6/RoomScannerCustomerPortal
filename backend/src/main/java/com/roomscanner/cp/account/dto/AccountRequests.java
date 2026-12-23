package com.roomscanner.cp.account.dto;

import java.time.LocalDate;
import java.time.Instant;
import java.util.UUID;

public final class AccountRequests {
    private AccountRequests() {}

    public record Phone(String callingCode, String number) {}
    public record Register(String email, Phone phone, String countryOfResidence, LocalDate birthday,
                           String passportNumber, String password, String repeatPassword) {}
    public record Registration(UUID customerId, String status) {}
    public record Login(String identifier, String callingCode, String password) {}
    public record Credentials(String accessToken, String tokenType, long expiresIn, String role) {}
    public record Session(Credentials body, String cookie, Instant expiresAt) {}
    public record Csrf(String headerName, String cookieName) {}
}
