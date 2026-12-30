package br.com.architecthero.notification;

import br.com.architecthero.commons.architecture.CleanArchitectureRules;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

class NotificationArchitectureTest {

    @Test
    void notificationServiceShouldRespectCleanArchitectureRules() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("br.com.architecthero.notification");

        CleanArchitectureRules.checkAll(classes, "br.com.architecthero.notification");
    }
}
