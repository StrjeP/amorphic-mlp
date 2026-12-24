plugins {
    `java-library`
    application
}

// When nothing running suits a caller, what could be made for them is tested and proposed, and the people it concerns
// decide (spec 09, sections 4 and 6). There is a command for whoever asked, to start what was approved, and to propose
// what could take its place.
version = "0.1.0"

application {
    mainClass = "dev.amorphic.making.Main"
    // Nothing here keeps a log, and three lines about that before each answer would help nobody.
    applicationDefaultJvmArgs = listOf("-Dslf4j.internal.verbosity=ERROR")
}

dependencies {
    // It answers what the Concierge can't.
    api(project(":concierge"))
    api(project(":approval"))
    // The test of whatever is put in front of a module.
    api(project(":front"))
    implementation(project(":records"))
    // The command's settings.
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.19.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
