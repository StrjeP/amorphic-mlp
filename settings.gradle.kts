plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "amorphic-mlp"

include("pricing-calc-core", "pricing-calc-service", "pricing-app", "addressing", "envelope", "access",
    "inventory-core", "inventory-service", "concierge", "governor-core", "governor-service", "topology", "composer",
    "catalogue", "catalogue-service", "planner", "expectation", "delivery", "pipeline-app", "pipeline-outsiders", "agent-app",
    "capacity-app", "capacity-job", "measure", "forced-change-app", "builds", "records", "approval")
project(":pricing-calc-core").projectDir = file("demos/pricing/services/java/pricing-calc-core")
project(":pricing-calc-service").projectDir = file("demos/pricing/services/java/pricing-calc-service")
project(":pricing-app").projectDir = file("demos/pricing/app")
project(":pipeline-app").projectDir = file("demos/pipeline/app")
project(":pipeline-outsiders").projectDir = file("demos/pipeline/outsiders")
project(":agent-app").projectDir = file("demos/agent/app")
project(":capacity-app").projectDir = file("demos/capacity/app")
project(":capacity-job").projectDir = file("demos/capacity/job")
project(":forced-change-app").projectDir = file("demos/forced-change/app")
project(":addressing").projectDir = file("amorphic-systems/addressing")
project(":envelope").projectDir = file("amorphic-systems/envelope")
project(":access").projectDir = file("amorphic-systems/access")
project(":inventory-core").projectDir = file("amorphic-systems/inventory-core")
project(":governor-core").projectDir = file("amorphic-systems/governor-core")
project(":inventory-service").projectDir = file("amorphic-systems/inventory-service")
project(":concierge").projectDir = file("amorphic-systems/concierge")
project(":governor-service").projectDir = file("amorphic-systems/governor-service")
project(":topology").projectDir = file("amorphic-systems/topology")
project(":composer").projectDir = file("amorphic-systems/composer")
project(":catalogue").projectDir = file("amorphic-systems/catalogue")
project(":catalogue-service").projectDir = file("amorphic-systems/catalogue-service")
project(":planner").projectDir = file("amorphic-systems/planner")
project(":expectation").projectDir = file("amorphic-systems/expectation")
project(":delivery").projectDir = file("amorphic-systems/delivery")
project(":measure").projectDir = file("amorphic-systems/measure")
project(":builds").projectDir = file("amorphic-systems/builds")
project(":records").projectDir = file("amorphic-systems/records")
project(":approval").projectDir = file("amorphic-systems/approval")
