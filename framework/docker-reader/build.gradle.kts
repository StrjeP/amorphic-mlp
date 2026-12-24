plugins {
    application
}

// Asks Docker what runs on this computer, and writes only what two agreed lenses show (spec 10, section 8). Run by hand
// or on a timer, by somebody who can already use Docker. Nothing else in the framework depends on it.
version = "0.1.0"

application {
    mainClass = "dev.amorphic.docker.Main"
}

dependencies {
    implementation(project(":lens"))
    // The form that every platform's reader writes.
    implementation(project(":inventory-core"))
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's examples, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
