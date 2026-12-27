package com.roomscanner.cp.account.controller;

import com.roomscanner.cp.account.dto.ActivationResend;
import com.roomscanner.cp.account.service.ActivationInternalApi;
import com.roomscanner.cp.shared.security.LoginSource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ActivationController {
    private final ActivationInternalApi activation;
    private final LoginSource source;

    ActivationController(ActivationInternalApi activation, LoginSource source) {
        this.activation = activation;
        this.source = source;
    }

    @PostMapping("/auth/activation/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void resend(@RequestBody(required = false) ActivationResend request, HttpServletRequest http) {
        activation.resend(request, source.of(http));
    }
}
