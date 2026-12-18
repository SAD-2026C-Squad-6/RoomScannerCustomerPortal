package com.roomscanner.cp.bookingpayment.service;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Gives the development payment stub a scheduler, so it can "pay" a few seconds later. */
@Configuration(proxyBeanMethods = false)
@Profile("dev")
@EnableScheduling
class DevPaymentStubConfiguration {
}
