package br.com.architecthero.auth;

import br.com.architecthero.commons.architecture.CleanArchitectureRules;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

class AuthArchitectureTest {

    private static final String BASE_PACKAGE = "br.com.architecthero.auth";

    @Test
    void shouldRespectCleanArchitecture() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(BASE_PACKAGE);

        CleanArchitectureRules.checkAll(classes, BASE_PACKAGE);
    }
}
