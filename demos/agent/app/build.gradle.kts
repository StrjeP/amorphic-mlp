plugins {
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

// The agent demo's app (docs/history/agent-pipeline-demo-plan.md). Every step of the support pipeline runs in here as a local
// capability, answering from recordings: no model is ever called (decision 5).
// It depends on the framework only, never on the other demos.
version = "0.1.0"

dependencies {
    // The shared governor: who may approve, and the decision log (the shared governor plan, slice 3).
    implementation(project(":approval"))
    // Records kept as JSON lines (the shared governor plan, slice 0).
    implementation(project(":records"))
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml")
    implementation(project(":addressing"))
    implementation(project(":access"))
    implementation(project(":envelope"))
    implementation(project(":topology"))
    implementation(project(":composer"))
    implementation(project(":catalogue"))
    implementation(project(":expectation"))
    implementation(project(":planner"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.withType<Test>().configureEach {
    // The demo's environment: its catalogue, policy, tickets and recordings.
    val env = rootProject.file("demos/agent/run")
    systemProperty("agent.env", env.absolutePath)
    inputs.files(fileTree(env) { include("*.yaml", "*.md", "schemas/**", "prompts/**", "tickets/**", "recordings/**", "judge/*.jsonl") })
        .withPropertyName("agentEnv").withPathSensitivity(PathSensitivity.RELATIVE)
}

// What the recording script sends a model that may only be sent anonymised tickets (AnonymiseTickets).
tasks.register<JavaExec>("anonymiseTickets") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "dev.amorphic.agent.AnonymiseTickets"
    args(rootProject.file("demos/agent/run").absolutePath)
}

// What the policy step's rules say to each ticket, for the recording script (PolicyClauses).
tasks.register<JavaExec>("policyClauses") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "dev.amorphic.agent.PolicyClauses"
    args(rootProject.file("demos/agent/run").absolutePath)
}
