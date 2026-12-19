package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.dto.GoogleData.*;
import com.roomscanner.cp.account.dto.AccountRequests.Session;

public interface GoogleInternalApi {
    void requireSignedOut(String cookie);
    Start begin(String source);
    Callback complete(String state, String binding, String code);
    Session login(String ticket, String binding, String source);
    Registered register(Signup form, String binding, String source);
}
