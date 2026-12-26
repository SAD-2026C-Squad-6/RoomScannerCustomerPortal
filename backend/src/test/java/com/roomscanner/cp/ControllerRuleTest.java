package com.roomscanner.cp;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tries rule 2 of {@link ModuleRulesTest} on the two example controllers in {@code rulesexample/}. */
class ControllerRuleTest {

    private static final String BASE = ModuleRulesTest.ROOT + ".rulesexample";
    private static final JavaClasses EXAMPLES = new ClassFileImporter().importPackages(BASE);

    @Test
    void anInterfaceAndARecordInsideItAreAllowed() {
        assertThat(problemsOf("GoodController")).isEmpty();
    }

    @Test
    void aClassWithTheNameANestedClassAndTheRootPackageAreRefused() {
        assertThat(problemsOf("BadController"))
                .hasSize(3)
                .anyMatch(problem -> problem.contains("ConcreteInternalApi"))
                .anyMatch(problem -> problem.contains("ExampleInternalApi$NestedClass"))
                .anyMatch(problem -> problem.contains("CpBackendApplication"));
    }

    private static List<String> problemsOf(String controller) {
        return ModuleRulesTest.controllerRuleFor(BASE).evaluate(EXAMPLES).getFailureReport().getDetails().stream()
                .filter(problem -> problem.contains(controller))
                .toList();
    }
}
