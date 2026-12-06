plugins {
    kotlin("multiplatform") version "2.3.0"
}
repositories { mavenCentral() }
kotlin {
    jvm {
        @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
        binaries {
            executable {
                mainClass.set("codes.yousef.summon.adaptivefixture.DemoServerKt")
            }
        }
    }
    js(IR) {
        browser {
            commonWebpackConfig {
                outputFileName = "fixture.js"
                devtool = "source-map"
            }
        }
        binaries.executable()
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "fixture.js"
                devtool = "source-map"
            }
        }
        binaries.executable()
    }
    sourceSets {
        commonMain.dependencies {
            implementation("codes.yousef:summon:0.9.1.0")
            implementation("codes.yousef:summon-adaptive:0.9.1.0")
            implementation("codes.yousef:summon-passkeys:0.9.1.0")
        }
        jvmMain.dependencies {
            implementation("io.ktor:ktor-server-cio:3.3.3")
        }
        val webMain by creating {
            dependsOn(commonMain.get())
        }
        jsMain {
            dependsOn(webMain)
        }
        wasmJsMain {
            dependsOn(webMain)
            dependencies {
                implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
            }
        }
    }
}

tasks.named("jsBrowserDevelopmentWebpack") {
    doLast {
        copy {
            from(layout.buildDirectory.dir("kotlin-webpack/js/developmentExecutable"))
            from(layout.buildDirectory.dir("processedResources/js/main"))
            into(layout.buildDirectory.dir("dist/js/developmentExecutable"))
        }
    }
}

tasks.named("wasmJsBrowserDevelopmentWebpack") {
    doLast {
        copy {
            from(layout.buildDirectory.dir("kotlin-webpack/wasmJs/developmentExecutable"))
            from(layout.buildDirectory.dir("processedResources/wasmJs/main"))
            into(layout.buildDirectory.dir("dist/wasmJs/developmentExecutable"))
        }
    }
}
