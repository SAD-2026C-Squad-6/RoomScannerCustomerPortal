package com.roomscanner.cp.account.service;

import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.roomscanner.cp.account.dto.AccountRequests.Phone;
import com.roomscanner.cp.account.dto.AccountRequests.Register;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

final class AccountValidation {
    private static final int MAX_PASSPORT_CHARACTERS = 32;
    private static final Pattern EMAIL = Pattern.compile("[a-z0-9_-]+@[a-z0-9_-]+(?:[.][a-z0-9_-]+)+");
    private AccountValidation() {}

    static boolean validLocalEmail(String email) {
        return email.length() <= 254 && EMAIL.matcher(email).matches();
    }

    static String registration(Register r) {
        String email = normalize(r.email());
        if (!validLocalEmail(email)) throw invalid("email", "invalid");
        phone(r.phone());
        if (r.birthday() == null) throw invalid("birthday", "required");
        country(r.countryOfResidence());
        // Count the same way as PassportCipher.masked, before hashing the password or writing a row.
        String passport = r.passportNumber();
        if (passport != null && passport.codePointCount(0, passport.length()) > MAX_PASSPORT_CHARACTERS) {
            throw invalid("passportNumber", "too_long");
        }
        String p = r.password();
        if (p == null || p.length() > 1024 || p.codePointCount(0, p.length()) < 8
                || p.codePoints().noneMatch(Character::isUpperCase) || p.codePoints().noneMatch(Character::isDigit)
                || p.codePoints().noneMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c))) {
            throw invalid("password", "weak");
        }
        if (!p.equals(r.repeatPassword())) throw invalid("repeatPassword", "mismatch");
        return email;
    }

    static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }

    static String phone(Phone phone) {
        if (phone == null || phone.callingCode() == null || !phone.callingCode().matches("[+][1-9][0-9]{0,2}")
                || !PhoneNumberUtil.getInstance().getSupportedCallingCodes().contains(Integer.parseInt(phone.callingCode()))
                || phone.number() == null || !phone.number().matches("[0-9]{1,12}")) {
            throw invalid("phone", "invalid");
        }
        return phone.callingCode() + phone.number();
    }

    static void country(String code) {
        if (code == null || !code.matches("[A-Z]{2}")) throw invalid("countryOfResidence", "invalid");
    }

    static ApiException invalid(String field, String issue) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Check your input.",
                List.of(new FieldIssue(field, issue)));
    }

    static ApiException duplicate(String field) {
        return new ApiException(HttpStatus.CONFLICT, "DUPLICATE_" + field.toUpperCase(Locale.ROOT),
                "Already registered.", List.of(new FieldIssue(field, "already_registered")));
    }
}
