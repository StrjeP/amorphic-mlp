// The customers' report (docs/capacity-demo-plan.md, act 2): a program of its own, so the memory it may use is its own.
// The capacity demo's app starts it each night. Plain Java, with no dependencies, so little of its memory is overhead.
tasks.jar {
    manifest { attributes("Main-Class" to "dev.amorphic.capacity.job.CustomerSpend") }
    archiveFileName = "capacity-demo-job.jar"
}
