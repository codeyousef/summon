pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
rootProject.name = "summon-adaptive-fixture"
includeBuild("../../..") {
    dependencySubstitution {
        substitute(module("codes.yousef:summon")).using(project(":summon-core"))
        substitute(module("codes.yousef:summon-adaptive")).using(project(":summon-adaptive"))
        substitute(module("codes.yousef:summon-passkeys")).using(project(":summon-passkeys"))
    }
}
