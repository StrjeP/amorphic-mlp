plugins {
    `java-library`
}

// The Concierge (spec 07): a caller says what it needs, and is told which running version to use, and where it is.
version = "0.1.0"

dependencies {
    api(project(":addressing"))
    // Every version there is, and how each is called.
    api(project(":catalogue"))
    // What is running now, and what the address table does with it.
    api(project(":inventory-core"))
    implementation(project(":records"))
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
