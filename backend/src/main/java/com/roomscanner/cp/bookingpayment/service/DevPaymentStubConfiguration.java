package com.roomscanner.cp.bookingpayment.service;

import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Gives the development payment stub a scheduler, so it can "pay" a few seconds later. */
@Configuration(proxyBeanMethods = false)
@Conditional(DevPaymentStubCondition.class)
@EnableScheduling
class DevPaymentStubConfiguration {
}
