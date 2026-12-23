package com.laundry;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The boundary test promised in section 5 of the plan.
 *
 * <p>{@link ApplicationModules#verify()} fails the build when a module imports a type
 * it is not allowed to use, when two modules form a cycle, or when a module reaches
 * into another module's {@code internal} packages or types.
 */
class ModularityTest {

    private static final ApplicationModules MODULES =
            ApplicationModules.of(LaundryApplication.class);

    @Test
    void containsThePlannedModules() {
        assertThat(MODULES.stream().map(module -> module.getBasePackage().getName()))
                .containsExactlyInAnyOrder(
                        "com.laundry.shared", "com.laundry.identity", "com.laundry.provider",
                        "com.laundry.booking", "com.laundry.fulfilment", "com.laundry.custody",
                        "com.laundry.money", "com.laundry.resolution", "com.laundry.notification",
                        "com.laundry.audit");
    }

    @Test
    void boundaryRulesHold() {
        MODULES.verify();
    }

    /**
     * Not an assertion: renders the module dependency diagram and per-module diagrams
     * as PlantUML into the build directory (passed in by Maven Surefire), regenerated
     * on every test run.
     */
    @Test
    void writesModuleDocumentation() {
        String outputFolder = System.getProperty(
                "laundry.modulithDocsDir", "target/spring-modulith-docs");

        Documenter.Options options = Documenter.Options.defaults()
                .withOutputFolder(Path.of(outputFolder).toAbsolutePath().toString());

        new Documenter(MODULES, options)
                .writeModulesAsPlantUml()
                .writeIndividualModulesAsPlantUml();
    }
}
