plugins {
    `java-library`
}

// Outcomes that deliver (decisions 8 and 14 of the data pipeline plan): a dataset is an inventory item (an id as its
// reference, what it realises, where it is stored, its content hash as the check), a location in an environment is
// a name showing one, and an append-only log records every delivery.
version = "0.1.0"

dependencies {
    api(project(":addressing"))
    api(project(":envelope"))
    api("com.fasterxml.jackson.core:jackson-databind:2.19.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
