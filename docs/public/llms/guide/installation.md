# Installation

## Gradle (Kotlin DSL)

Add Kapper to your `build.gradle.kts`:

```kotlin
dependencies {
    implementation("net.samyn:kapper:2.1.0")
}
```

For coroutine support, use:

```kotlin
dependencies {
    implementation("net.samyn:kapper-coroutines:2.1.0")
}
```

For the in-memory SQLite examples, add the test harness using the same version as core. The
harness is available starting with the 2.2 release. For pre-release testing, use a matching
snapshot from GitHub Packages.

```kotlin
dependencies {
    testImplementation("net.samyn:kapper-test:$kapperVersion")
}
```

For kotlinx-datetime mapping, add the optional `kapper-datetime` module and register its
converters. See [kotlinx-datetime mappings](https://driessamyn.github.io/kapper/llms/guide/mapping.md#kotlinx-datetime).

## Gradle (Groovy)

Add Kapper to your `build.gradle`:

```groovy
dependencies {
    implementation 'net.samyn:kapper:2.1.0'
}
```

## Maven

Add the following dependency to your `pom.xml`:

```xml
<dependency>
    <groupId>net.samyn</groupId>
    <artifactId>kapper</artifactId>
    <version>2.1.0</version>
</dependency>
```

## Snapshot Versions

Snapshot releases are published from the `main` branch to [GitHub Packages](https://github.com/driessamyn/kapper/packages).

To use snapshots, add GitHub packages as a repository:

```kotlin
repositories {
    mavenCentral()
    maven {
        name = "GitHubPackages"
        url = uri("https://maven.pkg.github.com/driessamyn/kapper")
        credentials {
            username = project.findProperty("gh.user") as String? ?: System.getenv("GH_USERNAME")
            password = project.findProperty("gh.key") as String? ?: System.getenv("GH_TOKEN")
        }
    }
}
```

## Database Drivers

You'll also need to include the JDBC driver for your database, for example:

### PostgreSQL
```kotlin
implementation("org.postgresql:postgresql:42.7.8")
```

### MySQL
```kotlin
implementation("com.mysql:mysql-connector-j:9.4.0")
```

### SQLite
```kotlin
implementation("org.xerial:sqlite-jdbc:3.50.3.0")
```

### Oracle
```kotlin
implementation("com.oracle.database.jdbc:ojdbc11:23.9.0.25.07")
```

### SQL Server
```kotlin
implementation("com.microsoft.sqlserver:mssql-jdbc:13.2.1.jre11")
```

## Connection Pooling (Recommended)

For production use, consider using a connection pool like [HikariCP](https://github.com/brettwooldridge/HikariCP):

```kotlin
implementation("com.zaxxer:HikariCP:5.0.1")
```

## GraalVM Native Image

Kapper includes reflection metadata in its core JAR as a stopgap for Native Image builds.
Auto-mapping uses reflection on the data classes and Java records your application supplies.
Add those classes to your application's `META-INF/native-image/<group>/<artifact>/reflect-config.json`.
Register the declared constructors for Kotlin data classes to include the synthetic constructor Kotlin
uses for default values. For Java records, register the record components and canonical constructor.
For example, a data class named `com.example.User` needs this entry.

```json
[
  {
    "name": "com.example.User",
    "allDeclaredConstructors": true
  }
]
```

Use a JDBC driver that supports Native Image and follow its configuration instructions. To collect
metadata for your application's model types, run representative queries with the GraalVM tracing
agent. [GraalVM tracing agent documentation](https://www.graalvm.org/jdk21/reference-manual/native-image/metadata/AutomaticMetadataCollection/)

## Next Steps

Now that Kapper is installed, continue with the [Quick Start Guide](https://driessamyn.github.io/kapper/llms/guide/quick-start.md) to see it in action.
