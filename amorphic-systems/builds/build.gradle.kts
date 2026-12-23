plugins {
    `java-library`
}

// What is inside each build (forced change demo plan, slice 2; walking skeleton plan, future story 7): a build is an
// artefact known by its hash, with the libraries it contains read from the jars themselves, and a notice about a
// library is answered with the builds that contain it and the way it got in.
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
