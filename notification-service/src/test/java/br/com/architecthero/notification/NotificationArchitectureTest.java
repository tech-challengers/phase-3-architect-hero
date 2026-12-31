package br.com.architecthero.notification;

import br.com.architecthero.commons.architecture.CleanArchitectureRules;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class NotificationArchitectureTest {

    @Test
    void notificationServiceShouldRespectCleanArchitectureRules() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("br.com.architecthero.notification");

        CleanArchitectureRules.checkAll(classes, "br.com.architecthero.notification");
    }

    /** Os identificadores gerados pelo serviço devem ser UUID v7 monotônicos, via {@code UuidGenerator}. */
    @Test
    void identifiersMustComeFromTheMonotonicGenerator() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("br.com.architecthero.notification");

        noClasses().should().callMethod(UUID.class, "randomUUID")
                .because("UUID v4 aleatório fragmenta os índices; use UuidGenerator.generate() do commons")
                .allowEmptyShould(true)
                .check(classes);
    }
}
