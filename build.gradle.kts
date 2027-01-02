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
        // The test cases that every build of pricing-calc has to pass, for the builds' own tests.
        systemProperty("pricing.cases", rootProject.file("demos/pricing/run/cases/pricing-calc-1.1.json").absolutePath)
    }
}

// Dependencies go one way: a demo may depend on the framework, never the reverse, and the demos never depend
// on each other. A framework project is any project whose directory is under framework/, and a project
// whose directory is under demos/<name>/ belongs to that demo.
val frameworkDir = rootProject.file("framework").toPath()
fun isFramework(p: Project) = p.projectDir.toPath().startsWith(frameworkDir)
fun demoOf(p: Project): String? {
    if (isFramework(p)) {
        return null
    }
    val dir = p.projectDir.relativeTo(rootProject.projectDir).invariantSeparatorsPath
    if (!dir.startsWith("demos/")) {
        throw GradleException("$dir is in neither the framework nor a demo")
    }
    return dir.split("/")[1]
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
    description = "Fails if a project under framework/ depends on a demo, or one demo depends on another."
    val violations = frameworkDependencyViolations
    doLast {
        val found = violations.get()
        if (found.isNotEmpty()) {
            throw GradleException(
                "Dependencies go one way: the framework (under framework/) depends on no demo, and the demos" +
                    " don't depend on each other:\n" + found.joinToString("\n") { "  - $it" })
        }
        logger.lifecycle("Dependencies OK: nothing under framework/ depends on a demo, and the demos are apart.")
    }
}

subprojects {
    tasks.named("check") { dependsOn(checkFrameworkDependencies) }
}
