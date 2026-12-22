package com.roomscanner.cp;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import java.util.List;

/**
 * The module rules of {@code docs/team-rules.md} §2, checked on every build (card #102). Before this test only a
 * reviewer checked them. A failure names the class and the import that broke a rule: fix the code, never loosen
 * the rule here; a real need for an exception goes to Tài first.
 * <p>
 * Only production classes are checked: a test may reach into any module.
 */
@AnalyzeClasses(packages = ModuleRulesTest.ROOT, importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleRulesTest {

    static final String ROOT = "com.roomscanner.cp";

    /** The business modules. {@code shared} is not one: everyone may use it. */
    static final List<String> MODULES = List.of(
            "account", "search", "bookingpayment", "premium", "eventnotification", "review");

    /** Rule 1: another module is used only through its {@code api} package (this applies to {@code shared} too). */
    @ArchTest
    static void modulesAreUsedOnlyThroughTheirApi(JavaClasses classes) {
        for (String module : MODULES) {
            String base = ROOT + "." + module;
            noClasses().that().resideOutsideOfPackage(base + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            base + ".controller..", base + ".service..", base + ".repository..", base + ".dto..")
                    .because("another module may use " + module + " only through " + module + ".api; shared may be"
                            + " used by everyone (docs/team-rules.md §2, rule 1)")
                    .check(classes);
        }
    }

    /** Rule 5: a business module has only the five folders, and no classes outside them. */
    @ArchTest
    static void modulesHaveOnlyTheFiveFolders(JavaClasses classes) {
        for (String module : MODULES) {
            String base = ROOT + "." + module;
            classes().that().resideInAPackage(base + "..")
                    .should().resideInAnyPackage(
                            base + ".api", base + ".controller", base + ".service", base + ".repository", base + ".dto")
                    .because("every business module has exactly api/, controller/, service/, repository/ and dto/;"
                            + " no web/, internal/, impl/ or util/ (docs/team-rules.md §2, rule 5)")
                    .check(classes);
        }
    }
}
