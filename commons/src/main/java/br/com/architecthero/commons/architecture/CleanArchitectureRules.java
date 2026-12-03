package br.com.architecthero.commons.architecture;

import br.com.architecthero.commons.domain.exception.DomainException;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.Architectures;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Conjunto reutilizável de regras ArchUnit para garantir Clean Architecture e DDD
 * em todos os microsserviços do repositório.
 *
 * <p>Convenção esperada de pacotes por microsserviço:
 * <pre>
 *   br.com.architecthero.{servico}
 *     ├── domain          (Entidades, Value Objects, Aggregate Roots, Domain Services, Repository Ports)
 *     ├── application     (Use Cases, Ports de entrada/saída, Commands/Queries)
 *     └── infrastructure  (Controllers REST, JPA Entities/Repositories, Kafka Producers/Consumers, Configs)
 * </pre>
 */
public final class CleanArchitectureRules {

    private CleanArchitectureRules() {
    }

    public static ArchRule domainShouldNotDependOnFrameworks(String basePackage) {
        return noClasses()
                .that().resideInAPackage(basePackage + "..domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta.persistence..",
                        "jakarta.servlet..",
                        "org.apache.kafka.."
                )
                .allowEmptyShould(true)
                .because("A camada de Domínio (DDD) deve permanecer pura e desacoplada de frameworks.");
    }

    public static ArchRule domainShouldNotDependOnOuterLayers(String basePackage) {
        return noClasses()
                .that().resideInAPackage(basePackage + "..domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        basePackage + "..application..",
                        basePackage + "..infrastructure.."
                )
                .allowEmptyShould(true)
                .because("Na Clean Architecture, o Domínio não pode depender das camadas Application ou Infrastructure.");
    }

    public static ArchRule applicationShouldNotDependOnInfrastructure(String basePackage) {
        return noClasses()
                .that().resideInAPackage(basePackage + "..application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        basePackage + "..infrastructure..",
                        "jakarta.persistence..",
                        "jakarta.servlet..",
                        "org.springframework.web..",
                        "org.springframework.kafka.."
                )
                .allowEmptyShould(true)
                .because("A camada de Aplicação deve depender apenas de abstrações (Ports) e do Domínio.");
    }

    public static ArchRule layeredArchitecture(String basePackage) {
        return Architectures.layeredArchitecture()
                .consideringOnlyDependenciesInLayers()
                .optionalLayer("Domain").definedBy(basePackage + "..domain..")
                .optionalLayer("Application").definedBy(basePackage + "..application..")
                .optionalLayer("Infrastructure").definedBy(basePackage + "..infrastructure..")
                .whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Infrastructure")
                .whereLayer("Application").mayOnlyBeAccessedByLayers("Infrastructure")
                .whereLayer("Infrastructure").mayNotBeAccessedByAnyLayer()
                .allowEmptyShould(true);
    }

    public static ArchRule domainExceptionsShouldExtendDomainException(String basePackage) {
        return classes()
                .that().resideInAPackage(basePackage + "..domain.exception..")
                .and().haveSimpleNameEndingWith("Exception")
                .should().beAssignableTo(DomainException.class)
                .allowEmptyShould(true)
                .because("Exceções de domínio devem herdar de DomainException.");
    }

    public static ArchRule noCyclicDependencies(String basePackage) {
        return slices()
                .matching(basePackage + ".(*)..")
                .should().beFreeOfCycles()
                .allowEmptyShould(true)
                .because("Dependências cíclicas entre pacotes violam a modularidade.");
    }

    /**
     * Executa toda a suíte padrão de Clean Architecture + DDD para um pacote base.
     */
    public static void checkAll(JavaClasses importedClasses, String basePackage) {
        domainShouldNotDependOnFrameworks(basePackage).check(importedClasses);
        domainShouldNotDependOnOuterLayers(basePackage).check(importedClasses);
        applicationShouldNotDependOnInfrastructure(basePackage).check(importedClasses);
        layeredArchitecture(basePackage).check(importedClasses);
        domainExceptionsShouldExtendDomainException(basePackage).check(importedClasses);
        noCyclicDependencies(basePackage).check(importedClasses);
    }
}
