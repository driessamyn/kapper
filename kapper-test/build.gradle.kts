plugins {
    id("kapper.library-conventions")
    id("kapper.library-publish")
}

dependencies {
    api(project(":kapper"))

    // The in-memory harness is backed by SQLite: an in-process, zero-configuration database.
    implementation(libs.sqlite.jdbc)

    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.slf4j.simple)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
