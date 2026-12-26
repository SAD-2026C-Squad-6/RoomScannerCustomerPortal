package com.roomscanner.cp;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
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
                            + " used by everyone (docs/team-rules.md section 2, rule 1)")
                    .check(classes);
        }
    }

    /**
     * Rule 2: a controller uses only its module's {@code XxxInternalApi} (in {@code service/}), its own {@code dto/}
     * and {@code shared}. Not its repositories or entities, not the service classes, not any {@code api}.
     */
    @ArchTest
    static void controllersUseOnlyTheirInternalApiAndDto(JavaClasses classes) {
        for (String module : MODULES) {
            controllerRuleFor(ROOT + "." + module).check(classes);
        }
    }

    /** Rule 2 for one module; {@code ControllerRuleTest} tries it on a good and a bad example. */
    static ArchRule controllerRuleFor(String base) {
        return noClasses().that().resideInAPackage(base + ".controller")
                .should().dependOnClassesThat(notAllowedForControllersOf(base))
                .because("a controller calls only its module's XxxInternalApi and uses its dto/ and shared"
                        + " (docs/team-rules.md section 2, rule 2)")
                .allowEmptyShould(true);
    }

    /** Rule 3: {@code repository/} classes are used only by the same module's {@code service/} and repositories. */
    @ArchTest
    static void repositoriesAreUsedOnlyByTheirServices(JavaClasses classes) {
        for (String module : MODULES) {
            String base = ROOT + "." + module;
            classes().that().resideInAPackage(base + ".repository")
                    .should().onlyHaveDependentClassesThat().resideInAnyPackage(base + ".service", base + ".repository")
                    .because("entities and repositories stay behind the module's services"
                            + " (docs/team-rules.md section 2, rule 3)")
                    .allowEmptyShould(true)
                    .check(classes);
        }
    }

    /** Rule 4: {@code api/} has its own types, so no entity or internal DTO leaves the module through it. */
    @ArchTest
    static void apiDoesNotUseItsModulesInsides(JavaClasses classes) {
        for (String module : MODULES) {
            String base = ROOT + "." + module;
            noClasses().that().resideInAPackage(base + ".api")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            base + ".repository", base + ".dto", base + ".service", base + ".controller")
                    .because("api/ is the module's public door: it has its own DTOs and never shows entities or"
                            + " internal DTOs (docs/team-rules.md section 2, rule 4)")
                    .allowEmptyShould(true)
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
                            + " no web/, internal/, impl/ or util/ (docs/team-rules.md section 2, rule 5)")
                    .check(classes);
        }
    }

    /**
     * Our own classes that a controller of this module must not use: everything in {@code com.roomscanner.cp} except
     * its own {@code controller/} and {@code dto/}, its own {@code XxxInternalApi} interfaces and {@code shared}.
     * A record declared inside such an interface is part of it.
     * Java, Spring and other libraries are not ours, so they are always allowed.
     */
    private static DescribedPredicate<JavaClass> notAllowedForControllersOf(String base) {
        return DescribedPredicate.describe(
                "are project classes other than its controller/, dto/, XxxInternalApi or shared",
                (JavaClass target) -> {
                    String pkg = target.getPackageName();
                    if (!isInOrBelow(pkg, ROOT)) {
                        return false;
                    }
                    if (pkg.equals(base + ".controller") || pkg.equals(base + ".dto")
                            || isInOrBelow(pkg, ROOT + ".shared")) {
                        return false;
                    }
                    boolean recordInsideInternalApi = target.isRecord()
                            && target.getEnclosingClass().filter(outer -> isInternalApi(outer, base)).isPresent();
                    return !isInternalApi(target, base) && !recordInsideInternalApi;
                });
    }

    /** A real interface in the module's {@code service/}: a class that only has the name doesn't count. */
    private static boolean isInternalApi(JavaClass type, String base) {
        return type.isInterface() && type.isTopLevelClass()
                && type.getPackageName().equals(base + ".service")
                && type.getSimpleName().endsWith("InternalApi");
    }

    /** With the dot, so that {@code sharedstuff} is not taken for a package of {@code shared}. */
    private static boolean isInOrBelow(String pkg, String parent) {
        return pkg.equals(parent) || pkg.startsWith(parent + ".");
    }
}
