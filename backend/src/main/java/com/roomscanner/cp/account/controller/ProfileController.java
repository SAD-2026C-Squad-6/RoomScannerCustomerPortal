package com.roomscanner.cp.account.controller;

import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import org.springframework.http.HttpStatus;

import com.roomscanner.cp.account.dto.AccountRequests.Phone;
import com.roomscanner.cp.account.dto.ProfileData.*;
import com.roomscanner.cp.account.service.ProfileInternalApi;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.security.Principal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/customers/me")
class ProfileController {
    private final ProfileInternalApi profiles;

    ProfileController(ProfileInternalApi profiles) {
        this.profiles = profiles;
    }

    private static ApiException invalid(String field, String reason) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid profile update.",
                java.util.List.of(new FieldIssue(field, reason)));
    }

    @GetMapping
    Profile get(Principal user) {
        return profiles.get(UUID.fromString(user.getName()));
    }

    @PutMapping
    Profile update(Principal user, @RequestBody Map<String, Object> body) {
        // Keep absent fields distinct from explicit nulls. Reject extra fields before any write.
        for (String field : body.keySet()) {
            if (!Set.of("phone", "countryOfResidence").contains(field)) throw invalid(field, "not_editable");
            if (body.get(field) == null) throw invalid(field, "invalid");
        }
        Phone phone = null;
        if (body.containsKey("phone")) {
            if (!(body.get("phone") instanceof Map<?, ?> p)) throw invalid("phone", "invalid");
            for (Object key : p.keySet()) {
                if (!Set.of("callingCode", "number").contains(key)) throw invalid("phone." + key, "not_editable");
            }
            if (!(p.get("callingCode") instanceof String prefix) || !(p.get("number") instanceof String number)) {
                throw invalid("phone", "invalid");
            }
            phone = new Phone(prefix, number);
        }
        Object country = body.get("countryOfResidence");
        if (country != null && !(country instanceof String)) throw invalid("countryOfResidence", "invalid");
        return profiles.update(UUID.fromString(user.getName()), new Update(phone, (String) country));
    }

    @PostMapping("/avatar")
    Avatar upload(Principal user, HttpServletRequest request) throws ServletException, IOException {
        if (request.getContentType() == null || !MediaType.MULTIPART_FORM_DATA_VALUE.equalsIgnoreCase(
                request.getContentType().split(";", 2)[0].strip())) throw invalid("file", "one_file_required");
        var parts = request.getParts();
        if (request.getQueryString() != null || parts.size() != 1) throw invalid("file", "one_file_required");
        var part = parts.iterator().next();
        if (!"file".equals(part.getName()) || part.getSubmittedFileName() == null
                || part.getSubmittedFileName().isBlank() || part.getSize() == 0) {
            throw invalid("file", "one_file_required");
        }
        byte[] bytes;
        try (var input = part.getInputStream()) {
            bytes = input.readNBytes(5242881);
        } catch (IOException failure) {
            throw new org.springframework.web.multipart.MultipartException("Cannot read upload", failure);
        }
        return profiles.upload(UUID.fromString(user.getName()), new Upload(part.getSubmittedFileName(),
                part.getContentType(), bytes));
    }
}
