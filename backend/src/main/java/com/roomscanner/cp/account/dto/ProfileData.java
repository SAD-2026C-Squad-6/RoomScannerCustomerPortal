package com.roomscanner.cp.account.dto;

import com.roomscanner.cp.account.dto.AccountRequests.Phone;
import java.time.LocalDate;
import java.util.UUID;

public final class ProfileData {
    private ProfileData() {}

    public record Profile(UUID customerId, String email, Phone phone, String countryOfResidence,
                          LocalDate birthday, String passportNumberMasked, String avatarUrl) {}
    public record Update(Phone phone, String countryOfResidence) {}
    public record Avatar(String avatarUrl) {}
    public record Upload(String name, String contentType, byte[] bytes) {}
}
