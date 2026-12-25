package com.roomscanner.cp.review.service;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Relay pending index updates even when payment and notification workers are disabled. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Profile("reviews")
class ReviewScheduling {}
