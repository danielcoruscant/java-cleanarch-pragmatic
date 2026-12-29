package com.cleanarchprag;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

class ArchitectureTest {

    private static final String DOMAIN = "com.cleanarchprag.domain..";
    private static final String APPLICATION = "com.cleanarchprag.application..";
    private static final String INPUT_PORTS = "com.cleanarchprag.application.port.in..";
    private static final String USE_CASES = "com.cleanarchprag.application.usecase..";
    private static final String OUTPUT_PORTS = "com.cleanarchprag.application.port.out..";
    private static final String CONFIGURATION = "com.cleanarchprag.configuration..";

    private static final JavaClasses PRODUCTION = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages("com.cleanarchprag");

    @Test
    void domainOnlyDependsOnJavaAndItself() {
        classes().that().resideInAPackage(DOMAIN)
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN)
                .check(PRODUCTION);
    }

    @Test
    void applicationIsIndependentOfFrameworksAndAdapters() {
        classes().that().resideInAPackage(APPLICATION)
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN, APPLICATION)
                .check(PRODUCTION);
    }

    @Test
    void inputPortsDoNotDependOnImplementationsOrOutputPorts() {
        classes().that().resideInAPackage(INPUT_PORTS)
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN, INPUT_PORTS)
                .check(PRODUCTION);
    }

    @Test
    void outputPortsOnlyExposeDomainAndJavaTypes() {
        classes().that().resideInAPackage(OUTPUT_PORTS)
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN)
                .check(PRODUCTION);
    }

    @Test
    void onlyApplicationUseCasesImplementInputPorts() {
        classes().that().implement(resideInAPackage(INPUT_PORTS))
                .should().resideInAPackage(USE_CASES)
                .check(PRODUCTION);
    }

    @Test
    void adaptersFollowTheDirectionOfThePorts() {
        noClasses().that().resideInAPackage("com.cleanarchprag.adapter.in..")
                .should().dependOnClassesThat().resideInAnyPackage(USE_CASES, OUTPUT_PORTS, CONFIGURATION)
                .check(PRODUCTION);
        noClasses().that().resideInAPackage("com.cleanarchprag.adapter.out..")
                .should().dependOnClassesThat().resideInAnyPackage(USE_CASES, INPUT_PORTS, CONFIGURATION)
                .check(PRODUCTION);
    }

    @Test
    void adaptersAreIndependentOfEachOther() {
        slices().matching("com.cleanarchprag.adapter.(*).(*)..")
                .should().notDependOnEachOther()
                .check(PRODUCTION);
    }
}
