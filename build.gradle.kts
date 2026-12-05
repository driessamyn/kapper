plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlinx.kover")
    alias(libs.plugins.sonar)
    alias(libs.plugins.git.semver)
}

repositories {
    mavenCentral()
}

dependencyLocking {
    lockAllConfigurations()
}

dependencies {
    kover(project(":kapper"))
    kover(project(":kapper-coroutines"))
    kover(project(":kapper-datetime"))
    kover(project(":kapper-test"))
}

semver {
    changeLogFormat = git.semver.plugin.changelog.ChangeLogFormat.defaultChangeLog
    releasePattern = "\\\\ABuild: release(?:\\\\([^()]+\\\\))?:"
}

val projectVersion = semver.version
subprojects {
    group = "net.samyn"
    version = projectVersion
}

tasks.check {
    dependsOn(":koverHtmlReport")
    dependsOn(":koverXmlReport")
}

// Resolve every lockable configuration across all projects so that
// `--write-locks` regenerates each project's lock file in one invocation.
tasks.register("resolveAndLockAll") {
    group = "build"
    description = "Resolve every lockable configuration across all projects so that `--write-locks` regenerates each project's lock file in one invocation"
    notCompatibleWithConfigurationCache("Filters configurations at execution time")
    doFirst {
        require(gradle.startParameter.isWriteDependencyLocks) {
            "$path must be run from the command line with the `--write-locks` flag"
        }
    }
    doLast {
        allprojects.forEach { project ->
            project.configurations.filter { it.isCanBeResolved }.forEach { it.resolve() }
        }
    }
}

// Generate all API documentation for the docs website
tasks.register("generateApiDocs") {
    group = "documentation"
    description = "Generate API documentation for all modules"
    
    dependsOn(":kapper:generateMarkdownDocs", ":kapper-coroutines:generateMarkdownDocs", ":kapper-datetime:generateMarkdownDocs", ":kapper-test:generateMarkdownDocs")
    
    doLast {
        val apiIndexFile = file("docs/api/index.md")
        apiIndexFile.writeText("""
# API Reference

## Modules

- [**kapper**](./kapper/) - Main ORM functionality
- [**kapper-coroutines**](./kapper-coroutines/) - Kotlin coroutines support
- [**kapper-datetime**](./kapper-datetime/) - kotlinx-datetime converters

- [**kapper-test**](./kapper-test/) - SQLite testing harness

## External Links

- [GitHub Repository](https://github.com/driessamyn/kapper)
- [Maven Central](https://central.sonatype.com/artifact/net.samyn/kapper)
        """.trimIndent())
    }
}

sonar {
    properties {
        property("sonar.projectKey", "driessamyn_kapper")
        property("sonar.organization", "driessamyn")
        property("sonar.host.url", "https://sonarcloud.io")
        property("sonar.coverage.jacoco.xmlReportPaths", "build/reports/kover/report.xml")
        property("sonar.coverage.exclusions", "benchmark/**,examples/**,docs-snippets/**")
        property("sonar.exclusions", "benchmark/**,examples/**,docs/**,docs-snippets/**,build-logic/**,buildSrc/**")
        property("sonar.junit.reportPaths", "**/build/test-results/*/")
    }
}
