plugins {
    java
    alias(libs.plugins.spring.boot)
}

group = "com.laundry"
version = "0.0.1-SNAPSHOT"
description = "Trust-first laundry marketplace backend: Spring Boot modular monolith"

// Windows + OneDrive: OneDrive briefly locks files under build/ while syncing, which makes
// Gradle fail with "Unable to delete directory". On such a machine, point the build output
// somewhere outside the synced folder by setting `laundry.localBuildDir` in your USER-level
// ~/.gradle/gradle.properties (never in this repository). CI and other machines keep the
// standard backend/build directory.
providers.gradleProperty("laundry.localBuildDir").orNull?.let { dir ->
    layout.buildDirectory.set(file(dir))
}

// ADR-002: the source level is Java 25 LTS.
// The build itself runs on whatever JDK Gradle finds (JDK 27 on this machine).
// `options.release = 25` makes javac compile against the Java 25 language level and
// API, so code that only works on newer JDKs fails the build instead of leaking in.
tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all"))
}

dependencies {
    // BOMs fix the versions of everything below; the dependency lines stay version-less.
    implementation(platform(libs.spring.boot.bom))
    implementation(platform(libs.spring.modulith.bom))

    // Web layer: Spring MVC + embedded server (Tomcat).
    implementation(libs.spring.boot.starter.webmvc)
    // Production-ready endpoints: /actuator/health, /actuator/info.
    implementation(libs.spring.boot.starter.actuator)
    // Spring Modulith: module model, event publication registry, boundary verification.
    implementation(libs.spring.modulith.starter.core)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.modulith.starter.test)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}
