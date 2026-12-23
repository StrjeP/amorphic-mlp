plugins {
    `java-library`
}

// Measurements of what a system runs on, followed over time (the capacity demo's plan, slice 1): each is an amount of
// one measure of one addressed thing on one day, kept in an append-only log, and a forecast is a straight line through
// the latest of them.
version = "0.1.0"

dependencies {
    api(project(":addressing"))
    implementation("com.fasterxml.jackson.core:jackson-databind:2.19.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
