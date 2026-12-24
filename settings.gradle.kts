plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "amorphic-mlp"

include("pricing-calc-core", "pricing-calc-service", "pricing-app", "addressing", "envelope", "access",
    "inventory-core", "inventory-service", "concierge", "governor-core", "governor-service", "topology", "composer",
    "catalogue", "catalogue-service", "planner", "expectation", "delivery", "pipeline-app", "pipeline-outsiders", "agent-app",
    "capacity-app", "capacity-job", "measure", "forced-change-app", "builds", "records", "approval", "lens", "docker-reader", "front",
    "making")
project(":pricing-calc-core").projectDir = file("demos/pricing/services/java/pricing-calc-core")
project(":pricing-calc-service").projectDir = file("demos/pricing/services/java/pricing-calc-service")
project(":pricing-app").projectDir = file("demos/pricing/app")
project(":pipeline-app").projectDir = file("demos/pipeline/app")
project(":pipeline-outsiders").projectDir = file("demos/pipeline/outsiders")
project(":agent-app").projectDir = file("demos/agent/app")
project(":capacity-app").projectDir = file("demos/capacity/app")
project(":capacity-job").projectDir = file("demos/capacity/job")
project(":forced-change-app").projectDir = file("demos/forced-change/app")
project(":addressing").projectDir = file("framework/addressing")
project(":envelope").projectDir = file("framework/envelope")
project(":access").projectDir = file("framework/access")
project(":inventory-core").projectDir = file("framework/inventory-core")
project(":governor-core").projectDir = file("framework/governor-core")
project(":inventory-service").projectDir = file("framework/inventory-service")
project(":concierge").projectDir = file("framework/concierge")
project(":governor-service").projectDir = file("framework/governor-service")
project(":topology").projectDir = file("framework/topology")
project(":composer").projectDir = file("framework/composer")
project(":catalogue").projectDir = file("framework/catalogue")
project(":catalogue-service").projectDir = file("framework/catalogue-service")
project(":planner").projectDir = file("framework/planner")
project(":expectation").projectDir = file("framework/expectation")
project(":delivery").projectDir = file("framework/delivery")
project(":measure").projectDir = file("framework/measure")
project(":builds").projectDir = file("framework/builds")
project(":records").projectDir = file("framework/records")
project(":approval").projectDir = file("framework/approval")
project(":lens").projectDir = file("framework/lens")
project(":docker-reader").projectDir = file("framework/docker-reader")
project(":front").projectDir = file("framework/front")
project(":making").projectDir = file("framework/making")
