plugins {
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

// The catalogue as its own service (spec 05): a FileCatalogue behind HTTP, for a `remote` binding of the
// address table's `catalogue` entry.
version = "0.1.0"

dependencies {
    implementation(project(":catalogue"))
    implementation("org.springframework.boot:spring-boot-starter-web")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}
