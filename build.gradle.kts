plugins {
    id("org.springframework.boot") version "3.5.7" apply false
    id("io.spring.dependency-management") version "1.1.7" apply false
}

subprojects {
    group = "dev.amorphic"

    apply(plugin = "java")

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion = JavaLanguageVersion.of(21)
    }

    repositories {
        mavenCentral()
    }

    dependencies {
        "testImplementation"(platform("org.junit:junit-bom:5.13.4"))
        "testImplementation"("org.junit.jupiter:junit-jupiter")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        // Shared golden vectors for contract tests.
        systemProperty("golden.vectors", rootProject.file("demos/pricing/run/golden/vectors.json").absolutePath)
    }
}

// Dependencies go one way: a demo may depend on the framework, never the reverse, and the demos never depend
// on each other. A framework project is any project whose directory is under amorphic-systems/; a project whose
// directory is under demos/<name>/ belongs to that demo. Those not moved there yet go by their names: one whose
// directory starts with pipeline-demo- belongs to the data pipeline demo, with agent-demo- to the agent demo,
// with capacity-demo- to the capacity demo, with forced-change-demo- to the forced change demo.
val frameworkDir = rootProject.file("amorphic-systems").toPath()
fun isFramework(p: Project) = p.projectDir.toPath().startsWith(frameworkDir)
fun demoOf(p: Project): String? {
    if (isFramework(p)) {
        return null
    }
    val dir = p.projectDir.relativeTo(rootProject.projectDir).invariantSeparatorsPath
    return when {
        dir.startsWith("demos/") -> dir.split("/")[1]
        dir.startsWith("pipeline-demo-") -> "pipeline"
        dir.startsWith("agent-demo-") -> "agent"
        dir.startsWith("capacity-demo-") -> "capacity"
        dir.startsWith("forced-change-demo-") -> "forced-change"
        else -> throw GradleException("$dir is in neither the framework nor a demo")
    }
}

val frameworkDependencyViolations = provider {
    subprojects.flatMap { p ->
        p.configurations.flatMap { c ->
            c.dependencies.withType<ProjectDependency>()
                .map { rootProject.project(it.path) }
                .mapNotNull { d ->
                    when {
                        isFramework(p) && !isFramework(d) ->
                            "${p.path} depends on demo project ${d.path} (configuration '${c.name}')"
                        demoOf(p) != null && demoOf(d) != null && demoOf(p) != demoOf(d) ->
                            "${p.path} (the ${demoOf(p)} demo) depends on ${d.path} (the ${demoOf(d)} demo)" +
                                " (configuration '${c.name}')"
                        else -> null
                    }
                }
        }
    }.distinct().sorted()
}

val checkFrameworkDependencies by tasks.registering {
    group = "verification"
    description = "Fails if a project under amorphic-systems/ depends on a demo, or one demo depends on another."
    val violations = frameworkDependencyViolations
    doLast {
        val found = violations.get()
        if (found.isNotEmpty()) {
            throw GradleException(
                "Dependencies go one way: the framework (under amorphic-systems/) depends on no demo, and the demos" +
                    " don't depend on each other:\n" + found.joinToString("\n") { "  - $it" })
        }
        logger.lifecycle("Dependencies OK: nothing under amorphic-systems/ depends on a demo, and the demos are apart.")
    }
}

subprojects {
    tasks.named("check") { dependsOn(checkFrameworkDependencies) }
}
