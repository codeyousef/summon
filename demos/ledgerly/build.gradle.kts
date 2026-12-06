plugins {
    kotlin("multiplatform") version "2.3.0"
    kotlin("plugin.serialization") version "2.3.0"
}
repositories { mavenCentral() }
kotlin {
    compilerOptions { optIn.add("kotlin.js.ExperimentalJsExport") }
    jvm {
        @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
        binaries { executable { mainClass.set("codes.yousef.summon.ledgerly.LedgerlyServerKt") } }
    }
    js(IR) {
        browser {
            commonWebpackConfig {
                outputFileName = "ledgerly.js"
                // Exposes the @JsExport'ed recording-stage controls as window.ledgerly.
                output = org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackOutput(
                    library = "ledgerly",
                    libraryTarget = org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackOutput.Target.UMD,
                    globalObject = "this"
                )
            }
        }
        binaries.executable()
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser { commonWebpackConfig { outputFileName = "ledgerly.js" } }
        binaries.executable()
    }
    sourceSets {
        commonMain.dependencies {
            implementation("codes.yousef:summon:0.9.1.1")
            implementation("codes.yousef:summon-adaptive:0.9.1.1")
            implementation("codes.yousef:summon-passkeys:0.9.1.1")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
        }
        jvmMain.dependencies { implementation("io.ktor:ktor-server-cio:3.3.3") }
        wasmJsMain {
            dependencies { implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0") }
        }
    }
}

for (target in listOf("js", "wasmJs")) {
    tasks.named("${target}BrowserDevelopmentWebpack") {
        doLast {
            delete(layout.buildDirectory.dir("dist/$target"))
            copy {
                from(layout.buildDirectory.dir("kotlin-webpack/$target/developmentExecutable"))
                into(layout.buildDirectory.dir("dist/$target"))
            }
        }
    }
}
