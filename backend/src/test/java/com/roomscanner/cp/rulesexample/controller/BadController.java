package com.roomscanner.cp.rulesexample.controller;

import com.roomscanner.cp.CpBackendApplication;
import com.roomscanner.cp.rulesexample.service.ConcreteInternalApi;
import com.roomscanner.cp.rulesexample.service.ExampleInternalApi;

/** Example for {@code ControllerRuleTest}: each field breaks rule 2. */
class BadController {
    ConcreteInternalApi concrete;
    ExampleInternalApi.NestedClass nested;
    CpBackendApplication application;
}
