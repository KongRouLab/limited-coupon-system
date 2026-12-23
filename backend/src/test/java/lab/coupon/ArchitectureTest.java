package lab.coupon;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchitectureTest {
    private static final JavaClasses PRODUCTION = new ClassFileImporter()
            .importUrl(CouponApplication.class.getProtectionDomain().getCodeSource().getLocation());

    @Test void controllersUseServicesForDataAccess() {
        classes().that().haveSimpleNameEndingWith("Repository")
                .should().resideInAPackage("..repository..").check(PRODUCTION);
        classes().that().haveSimpleNameEndingWith("Service")
                .should().resideInAPackage("..service..").check(PRODUCTION);
        classes().that().areAnnotatedWith(RestController.class)
                .should().resideInAPackage("..controller..").check(PRODUCTION);
        noClasses().that().resideInAPackage("..controller..").should().dependOnClassesThat()
                .resideInAnyPackage("..repository..", "..redis..", "..entity..", "..messaging..",
                        "org.springframework.data..", "jakarta.persistence..").check(PRODUCTION);
    }

    @Test void servicesAreIndependentOfHttp() {
        noClasses().that().resideInAnyPackage("..service..", "..dto..").should().dependOnClassesThat()
                .resideInAnyPackage("..controller..", "..common.web..", "org.springframework.http..",
                        "org.springframework.web..", "jakarta.servlet..").check(PRODUCTION);
    }

    @Test void persistenceDoesNotCallApplicationLayers() {
        noClasses().that().resideInAnyPackage("..repository..", "..entity..", "..redis..")
                .should().dependOnClassesThat().resideInAnyPackage("..controller..", "..service..")
                .check(PRODUCTION);
    }

    @Test void dataAccessAndEntitiesStayInsideTheirModule() {
        for (JavaClass origin : PRODUCTION) {
            for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                String target = dependency.getTargetClass().getPackageName();
                if (target.matches("lab[.]coupon[.][^.]+[.](repository|entity|redis)([.].*)?")) {
                    assertTrue(origin.getPackageName().startsWith("lab.coupon." + target.split("[.]")[2] + "."),
                            dependency::getDescription);
                }
            }
        }
    }

    @Test void businessModulesAreAcyclic() {
        slices().matching("lab.coupon.(*)..").should().beFreeOfCycles().check(PRODUCTION);
    }
}
