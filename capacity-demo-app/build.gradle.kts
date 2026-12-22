plugins {
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

// The capacity demo's app, "Making room" (docs/history/capacity-demo-plan.md): a nightly report, and the disk it fills.
// It depends on the framework only, never on another demo.
version = "0.1.0"

dependencies {
    // Records kept as JSON lines (the shared governor plan, slice 0).
    implementation(project(":records"))
    // One decision log, approvals and approvals in advance (the shared governor plan, slice 4).
    implementation(project(":approval"))
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation(project(":addressing"))
    implementation(project(":access"))
    implementation(project(":topology"))
    implementation(project(":composer"))
    implementation(project(":catalogue"))
    implementation(project(":delivery"))
    implementation(project(":expectation"))
    // A move is planned from its steps' contracts (slice 4).
    implementation(project(":planner"))
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml")
    // The disk measured each night, and the line drawn forward (slice 1).
    implementation(project(":measure"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.withType<Test>().configureEach {
    // The demo's environment: its catalogue.
    systemProperty("capacity.env", rootProject.file("capacity-demo-env").absolutePath)
    // The customers' report's program: started, never depended on.
    inputs.files(project(":capacity-demo-job").tasks.named("jar"))
    systemProperty("capacity.job", rootProject.file("capacity-demo-job/build/libs/capacity-demo-job.jar").absolutePath)
}
