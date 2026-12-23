plugins {
    `java-library`
}

// The catalogue (spec 05): what exists and may run, served whole with its version, kept as a copy by
// readers and refreshed by change events. Plain library (no Spring), so it runs in-process or behind
// its own service (catalogue-service). RemoteCatalogue is the client for the service.
version = "0.1.0"

dependencies {
    api(project(":addressing"))
    api(project(":envelope"))
    // The catalogue keeps the recipes for outcomes (spec 04).
    api(project(":composer"))
    // A version's contract (requires, ensures) is the planner's type: any version with one is an action.
    api(project(":planner"))
    api("com.fasterxml.jackson.core:jackson-databind:2.19.2")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.19.2")
    // Each aspect's body is checked against its schema, a JSON Schema the catalogue holds (spec 05, pass 4).
    implementation("com.networknt:json-schema-validator:1.5.8")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
