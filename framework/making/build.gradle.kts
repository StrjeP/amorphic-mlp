plugins {
    `java-library`
}

// When nothing running suits a caller, what could be made for them is tested and proposed, and the people it concerns
// decide (spec 09, sections 4 and 6). Nothing is started here.
version = "0.1.0"

dependencies {
    // It answers what the Concierge can't.
    api(project(":concierge"))
    api(project(":approval"))
    // The test of whatever is put in front of a module.
    api(project(":front"))
    implementation(project(":records"))
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
