# Native Image smoke test

From the repository root, use GraalVM for JDK 21 and run the smoke test.
Put `native-image` on your `PATH` or set `GRAALVM_HOME` to the GraalVM JDK directory.

```sh
./gradlew -I core/src/test/native-image/smoke.init.gradle.kts :kapper:nativeImageSmokeTest
```

The smoke test uses the packaged Kapper JAR and an in-memory SQLite database. It checks
that the executable can bind a named parameter, apply a Kotlin constructor default
and map a Java record. The fixture supplies its own model reflection metadata, as
described in the [installation guide](../../../../docs/guide/installation.md#graalvm-native-image).
