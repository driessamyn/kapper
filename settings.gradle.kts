plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("com.gradle.develocity") version "4.6.1"
}

develocity {
    buildScan {
        termsOfUseUrl = "https://gradle.com/terms-of-service"
        termsOfUseAgree = "yes"
    }
}

rootProject.name = "kapper"
include("benchmark","core", "coroutines", "datetime", "examples:kotlin-example", "examples:java-example", "docs-snippets", "kapper-test")
project(":benchmark").name = "kapper-benchmark"
project(":core").name = "kapper"
project(":coroutines").name = "kapper-coroutines"
project(":datetime").name = "kapper-datetime"
project(":examples:kotlin-example").name = "kapper-kotlin-example"
project(":examples:java-example").name = "kapper-java-example"
