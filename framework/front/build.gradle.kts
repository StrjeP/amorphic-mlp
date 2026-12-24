plugins {
    `java-library`
}

// Lets somebody who can only ask over REST use a module of ours, and checks that they get the same answers (spec 02,
// section 7). It uses the small web server that comes with Java, so whatever it is put in front of needs nothing more.
version = "0.1.0"

dependencies {
    api(project(":access"))
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.19.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
}

// ReadmeTest checks the page's examples, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
