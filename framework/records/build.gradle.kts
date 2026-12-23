plugins {
    `java-library`
}

// Records kept as JSON lines: appended, never changed, and read back on start (the shared governor plan, slice 0).
// Every demo keeps its records this way; the decision log will be written through it until it becomes a store.
version = "0.1.0"

dependencies {
    implementation("com.fasterxml.jackson.core:jackson-databind:2.19.2")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.19.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
}
