package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.dto.ActivationResend;

public interface ActivationInternalApi {
    void resend(ActivationResend request, String source);
}
