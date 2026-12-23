plugins {
    application
}

val rewrite = "8.90.4"

dependencies {
    implementation("org.openrewrite:rewrite-core:$rewrite")
    implementation("org.openrewrite:rewrite-java:$rewrite")
    implementation("org.openrewrite:rewrite-java-21:$rewrite")
    implementation("org.openrewrite:rewrite-yaml:$rewrite")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.16")
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

application {
    mainClass = "slice0.Rewrite"
}
