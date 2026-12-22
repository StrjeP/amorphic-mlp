plugins {
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

// The data pipeline demo's app (docs/history/data-pipeline-demo-plan.md). Every team's step runs in here as a local
// capability (decision 12); the composer runs the daily sales report's recipe from the demo's own catalogue.
// It depends on the framework only, never on the pricing demo.
version = "0.1.0"

dependencies {
    // The shared governor: approvals and the decision log (the shared governor plan, slice 2).
    implementation(project(":approval"))
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml")
    implementation(project(":addressing"))
    implementation(project(":access"))
    implementation(project(":topology"))
    implementation(project(":composer"))
    implementation(project(":catalogue"))
    // Reads the report's recipe against its steps' contracts (slice 1).
    implementation(project(":planner"))
    // Deliveries to the report's location, and the expectation each night is judged by (slice 6).
    implementation(project(":delivery"))
    implementation(project(":expectation"))
    // Each night's sales by book, kept as JSON lines (act 2).
    implementation(project(":records"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.withType<Test>().configureEach {
    // The demo's environment: its catalogue and sample data.
    // The people outside, played by a program of their own (act 2).
    inputs.files(project(":pipeline-demo-outsiders").tasks.named("jar"))
    systemProperty("pipeline.outsiders", rootProject.file("pipeline-demo-outsiders/build/libs/pipeline-demo-outsiders.jar").absolutePath)
    systemProperty("pipeline.env", rootProject.file("pipeline-demo-env").absolutePath)
}
