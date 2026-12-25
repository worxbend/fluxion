// Shared Java setup for every module. Module files hold only what differs.
val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

subprojects {
    apply(plugin = "java-library")

    group = "io.worxbend.lodeember"
    version = "0.1.0"

    extensions.configure<JavaPluginExtension> {
        toolchain { languageVersion = JavaLanguageVersion.of(25) }
    }

    dependencies {
        "testImplementation"(platform(catalog.findLibrary("junit-bom").get()))
        "testImplementation"(catalog.findLibrary("junit-jupiter").get())
        "testRuntimeOnly"(catalog.findLibrary("junit-launcher").get())
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all,-serial,-processing", "-Werror"))
    }

    tasks.withType<Test>().configureEach {
        maxParallelForks = 1
        maxHeapSize = "2g"
        // Two tests at a time. A test that needs a full-size world takes @ResourceLock("big-world"), to bound memory.
        systemProperty("junit.jupiter.execution.parallel.enabled", "true")
        systemProperty("junit.jupiter.execution.parallel.mode.default", "concurrent")
        systemProperty("junit.jupiter.execution.parallel.config.strategy", "fixed")
        systemProperty("junit.jupiter.execution.parallel.config.fixed.parallelism", "2")
        systemProperty("junit.jupiter.execution.timeout.default", "60s")
        testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    }

    // Many-seed and long-run tests carry @Tag("slow") and run only on request: ./gradlew slowTest
    tasks.named<Test>("test") { useJUnitPlatform { excludeTags("slow") } }
    val test = extensions.getByType<SourceSetContainer>()["test"]
    tasks.register<Test>("slowTest") {
        group = "verification"
        testClassesDirs = test.output.classesDirs
        classpath = test.runtimeClasspath
        useJUnitPlatform { includeTags("slow") }
        failOnNoDiscoveredTests = false
    }
}
