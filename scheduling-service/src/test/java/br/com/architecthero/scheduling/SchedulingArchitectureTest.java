package br.com.architecthero.scheduling;

import br.com.architecthero.commons.architecture.CleanArchitectureRules;
import br.com.architecthero.commons.domain.model.AggregateRoot;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class SchedulingArchitectureTest {

    private static final String BASE_PACKAGE = "br.com.architecthero.scheduling";

    @Test
    @DisplayName("Should strictly comply with Clean Architecture and DDD rules")
    void shouldRespectCleanArchitectureRules() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(BASE_PACKAGE);

        CleanArchitectureRules.checkAll(classes, BASE_PACKAGE);

        noClasses()
                .that().resideInAnyPackage(BASE_PACKAGE + "..domain..", BASE_PACKAGE + "..application..")
                .should().beAnnotatedWith(Transactional.class)
                .orShould().dependOnClassesThat().resideInAnyPackage("org.springframework.transaction..")
                .because("Domain e Application devem permanecer livres de Spring Transaction.")
                .check(classes);

        classes()
                .that().resideInAPackage(BASE_PACKAGE + "..domain.model..")
                .and().areTopLevelClasses()
                .should().beAssignableTo(AggregateRoot.class)
                .because("Agregados de domínio devem estender AggregateRoot do commons.")
                .check(classes);

        classes()
                .that().resideInAPackage(BASE_PACKAGE + "..infrastructure.web.controller..")
                .and().areAnnotatedWith(RestController.class)
                .should().haveSimpleNameEndingWith("Controller")
                .check(classes);
    }
}
