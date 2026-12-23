plugins {
    `java-library`
}

// Expectations (decisions 24 and 25 of the data pipeline plan): an outcome qualified by what "done properly" means,
// a quality pass and a deadline with two boundaries, and what to do when it is met or breached. The watcher judges
// a cycle, and notices when nothing has arrived.
version = "0.1.0"

dependencies {
    api(project(":envelope"))
    // An open expectation's record is kept as JSON lines.
    implementation(project(":records"))
    api("com.fasterxml.jackson.core:jackson-databind:2.19.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
