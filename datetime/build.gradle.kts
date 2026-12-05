plugins {
    id("kapper.library-conventions")
    id("kapper.library-publish")
}

dependencies {
    api(project(":kapper"))
    api(libs.kotlinx.datetime)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    integrationTestImplementation(libs.junit.jupiter)
    integrationTestImplementation(libs.test.containers.postgresql)
    integrationTestRuntimeOnly(libs.duckdb.jdbc)
    integrationTestRuntimeOnly(libs.postgresql.driver)
    integrationTestRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
