plugins {
    `java-library`
}

// Lenses (spec 08): one addressed item, seen by somebody for one purpose, with only what that purpose needs.
version = "0.1.0"

dependencies {
    api(project(":addressing"))
    // An item's details are aspects, in the same shape as an envelope's.
    api(project(":envelope"))
    // A lens is used only once two people have agreed to it.
    api(project(":approval"))
    implementation(project(":records"))
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.19.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
