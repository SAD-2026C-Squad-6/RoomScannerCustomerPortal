package com.roomscanner.cp.rulesexample.service;

/** Example for {@code ControllerRuleTest}: a controller may use this interface and its record, not its class. */
public interface ExampleInternalApi {

    SavedExample save();

    record SavedExample(boolean isNew) {
    }

    class NestedClass {
    }
}
