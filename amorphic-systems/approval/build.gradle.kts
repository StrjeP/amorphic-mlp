plugins {
    `java-library`
}

// Proposals, who may approve them, and the decisions they lead to, shared by every demo's governor (the shared
// governor plan, slice 1). A demo works out what to propose; this records approvals and says where each proposal
// stands, read back from one decision log per demo.
version = "0.1.0"

dependencies {
    api(project(":addressing"))
    api("com.fasterxml.jackson.core:jackson-databind:2.19.2")
    implementation(project(":records"))
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.19.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
