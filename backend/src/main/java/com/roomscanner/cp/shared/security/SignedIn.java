package com.roomscanner.cp.shared.security;

import com.roomscanner.cp.shared.error.ApiException;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * Who is calling, for controllers: the signed-in account's ID, never an ID from the request body or URL (#34 §2).
 * The principal's name is the account ID, both for the dev customer (#29) and for a real session (#82).
 */
public final class SignedIn {

    private SignedIn() {
    }

    /** @throws ApiException 401 when nobody is signed in (Security already refuses this once #82 is merged) */
    public static UUID idOf(Principal user) {
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ACCESS_TOKEN_INVALID", "Please sign in.");
        }
        return UUID.fromString(user.getName());
    }
}
