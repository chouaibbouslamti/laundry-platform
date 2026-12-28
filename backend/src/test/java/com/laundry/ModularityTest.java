package com.laundry;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ImportOption;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * The boundary test promised in section 5 of the plan.
 *
 * <p>{@link ApplicationModules#verify()} fails the build when a module imports a type it is not
 * allowed to use, when two modules form a cycle, or when a module reaches into another module's
 * {@code internal} packages or types.
 *
 * <p>Only production classes ({@code src/main/java}) are verified. Test classes live on the same
 * classpath but are not part of a module: integration tests deliberately span modules (they drive
 * an order through {@code fulfilment} and then exercise {@code money}) and would otherwise create
 * false dependencies and cycles.
 *
 * <p>The exclusion is written by hand instead of using ArchUnit's predefined {@code
 * DoNotIncludeTests} option: that option only recognises {@code .../target/test-classes/...}, while
 * this project redirects Maven's build directory outside OneDrive. Matching the unambiguous {@code
 * /test-classes/} path segment works wherever the build directory lives.
 */
class ModularityTest {

  private static final ImportOption EXCLUDE_TEST_CLASSES =
      location -> !location.asURI().toString().contains("/test-classes/");

  private static final ApplicationModules MODULES =
      ApplicationModules.of(LaundryApplication.class, EXCLUDE_TEST_CLASSES);

  @Test
  void containsThePlannedModules() {
    assertThat(MODULES.stream().map(module -> module.getBasePackage().getName()))
        .containsExactlyInAnyOrder(
            "com.laundry.shared",
            "com.laundry.identity",
            "com.laundry.provider",
            "com.laundry.booking",
            "com.laundry.fulfilment",
            "com.laundry.custody",
            "com.laundry.money",
            "com.laundry.resolution",
            "com.laundry.notification",
            "com.laundry.audit");
  }

  @Test
  void boundaryRulesHold() {
    MODULES.verify();
  }

  /**
   * Not an assertion: renders the module dependency diagram and per-module diagrams as PlantUML
   * into the build directory (passed in by Maven Surefire), regenerated on every test run.
   */
  @Test
  void writesModuleDocumentation() {
    String outputFolder =
        System.getProperty("laundry.modulithDocsDir", "target/spring-modulith-docs");

    Documenter.Options options =
        Documenter.Options.defaults()
            .withOutputFolder(Path.of(outputFolder).toAbsolutePath().toString());

    new Documenter(MODULES, options).writeModulesAsPlantUml().writeIndividualModulesAsPlantUml();
  }
}
