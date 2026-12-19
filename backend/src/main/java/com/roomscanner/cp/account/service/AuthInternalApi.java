package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.dto.AccountRequests.Login;
import com.roomscanner.cp.account.dto.AccountRequests.Register;
import com.roomscanner.cp.account.dto.AccountRequests.Registration;
import com.roomscanner.cp.account.dto.AccountRequests.Session;
import com.roomscanner.cp.shared.security.AccessTokens;

public interface AuthInternalApi {
    Registration register(Register request);
    Registration activate(String token);
    Session login(Login request, String source);
    Session refresh(String cookie);
    boolean logout(AccessTokens.Verified access, String cookie);
}
