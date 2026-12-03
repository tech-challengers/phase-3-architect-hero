package br.com.architecthero.commons.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Valida que o próprio módulo commons respeita integralmente as regras de Clean Architecture e DDD.
 */
class CommonsArchitectureTest {

    @Test
    void commonsShouldRespectCleanArchitectureRules() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("br.com.architecthero.commons");

        CleanArchitectureRules.checkAll(classes, "br.com.architecthero.commons");
    }
}
