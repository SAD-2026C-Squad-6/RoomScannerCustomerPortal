package com.roomscanner.cp.account.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Existing Google and seed addresses can have dots, even though new local registrations cannot. */
public record ActivationResend(@NotBlank @Size(max = 254) @Email(regexp = ".+@.+[.].+") String email) {}
