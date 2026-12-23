plugins {
    `java-library`
}

// The inventory: an in-memory picture of the running system, built from observation.
// Plain library (no Spring) so it can run in-process in the app or behind its own service
// (inventory-service). RemoteInventory is the client for the service.
version = "0.1.0"

dependencies {
    api(project(":addressing"))
    api(project(":envelope"))
    // What the inventory compares the running system against (spec 05).
    api(project(":catalogue"))
    // How long a deployment may take, and the record of what was seen (spec 07, section 5).
    api(project(":expectation"))
    implementation(project(":records"))
    api("com.fasterxml.jackson.core:jackson-databind:2.19.2")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.19.2")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.19.2")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
