import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.tasks.SourceSetContainer

gradle.afterProject {
    if (path == ":kapper") {
        val sqliteDriver =
            configurations.named("integrationTestRuntimeClasspath").map { runtime ->
                runtime.incoming.artifactView {
                    componentFilter {
                        it is ModuleComponentIdentifier && it.group == "org.xerial" && it.module == "sqlite-jdbc"
                    }
                }.files
            }
        val testOutput = extensions.getByType<SourceSetContainer>().named("test").map { it.output }
        val coreJar = tasks.named<Jar>("jar")
        val smokeClasspath = files(testOutput, coreJar, configurations.named("runtimeClasspath"), sqliteDriver)
        val smokeConfig = layout.projectDirectory.dir("src/test/native-image")
        val smokeDir = layout.buildDirectory.dir("native-image-smoke")
        val smokeExecutable = smokeDir.map { it.file("kapper-smoke") }
        val nativeImage = providers.environmentVariable("GRAALVM_HOME").map { "$it/bin/native-image" }.orElse("native-image")

        val nativeImageVersion =
            providers.exec {
                commandLine(nativeImage.get(), "--version")
            }.standardOutput.asText.map { it.trim() }

        val buildNativeImageSmoke by tasks.registering(Exec::class) {
            description = "Builds the Kapper SQLite smoke test with GraalVM Native Image."
            group = "verification"
            dependsOn(tasks.named("testClasses"), coreJar)
            inputs.files(smokeClasspath).withPropertyName("classpath")
            inputs.file(smokeConfig.file("reflect-config.json"))
            inputs.property("nativeImage", nativeImage)
            inputs.property("nativeImageVersion", nativeImageVersion)
            outputs.dir(smokeDir)
            executable = nativeImage.get()
            doFirst {
                args(
                    "--no-fallback",
                    "-Ob",
                    "-H:ConfigurationFileDirectories=${smokeConfig.asFile.absolutePath}",
                    "-cp",
                    smokeClasspath.asPath,
                    "-o",
                    smokeExecutable.get().asFile.absolutePath,
                    "net.samyn.kapper.nativeimage.NativeImageSmokeKt",
                )
            }
        }

        tasks.register<Exec>("nativeImageSmokeTest") {
            description = "Runs the Kapper SQLite smoke test as a native executable."
            group = "verification"
            dependsOn(buildNativeImageSmoke)
            executable = smokeExecutable.get().asFile.absolutePath
        }
    }
}
