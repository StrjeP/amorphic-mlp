plugins {
    `java-library`
}

// The planner: finds a sequence of actions that turns the data you have into the data you want, from each
// action's contract (what it requires and ensures, field by field), and turns a plan into a recipe the
// composer runs. Fewest steps for now; costs and composed actions come next.
version = "0.1.0"

dependencies {
    api(project(":addressing"))
    // A plan becomes a recipe (spec 04).
    api(project(":composer"))
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testImplementation("org.assertj:assertj-core:3.27.3")
    testImplementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.19.2")
    testImplementation(project(":access"))
}

// ReadmeTest checks the page's example, so a change to the page runs the tests.
tasks.test {
    inputs.file("README.md")
}
