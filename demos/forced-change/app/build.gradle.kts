plugins {
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

// The forced change demo's app, "Patched by Friday" (docs/history/forced-change-demo-plan.md): a shop's six small services.
// It depends on the framework only, never on another demo.
version = "0.1.0"

dependencies {
    // Records kept as JSON lines (the shared governor plan, slice 0).
    implementation(project(":records"))
    // One decision log (the shared governor plan, slice 5).
    implementation(project(":approval"))
    // What is inside each build, and which builds a notice is about (slice 2).
    implementation(project(":builds"))
    // Planning what to do about a notice, weighed in tokens (slice 5).
    implementation(project(":planner"))
    implementation(project(":addressing"))
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.withType<Test>().configureEach {
    // The demo's environment: its libraries, services, cases and requests.
    val environment = rootProject.file("demos/forced-change/run")
    inputs.files(fileTree(environment) { exclude(".run/**", "slice0/**") })
    systemProperty("forced.env", environment.absolutePath)
}

// Rewrites are run by OpenRewrite (Apache 2.0 licensed parts only: core, Java and YAML), shut in by Rewriting.
val rewrite = "8.90.4"
dependencies {
    implementation("org.openrewrite:rewrite-core:$rewrite")
    implementation("org.openrewrite:rewrite-java:$rewrite")
    implementation("org.openrewrite:rewrite-java-21:$rewrite")
    implementation("org.openrewrite:rewrite-yaml:$rewrite")
}
