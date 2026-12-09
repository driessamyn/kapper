# Companion

```kotlin
object Companion
```

## Functions
### create

```kotlin
fun create(vararg schema: String): InMemoryDatabase
```

Creates a fresh, empty in-memory database and runs [`schema`](https://driessamyn.github.io/kapper/api/kapper-test/net.samyn.kapper.test/-in-memory-database/-companion/create.html) against it.

# InMemoryDatabase

```kotlin
class InMemoryDatabase : AutoCloseable
```

An in-memory SQLite database for testing Kapper-backed code without a server or Docker.

This is test tooling: it exists so a test (or an agent verifying Kapper usage) can create a schema, run real SQL, and see results in seconds. Do not use it as an application database.

The database is shared by every [`dataSource`](https://driessamyn.github.io/kapper/api/kapper-test/net.samyn.kapper.test/-in-memory-database/data-source.html) connection, so schema and data created on one connection are visible on the next. SQLite discards the data after both the keeper and every borrowed connection close.

<strong>Example</strong>:

```kotlin
InMemoryDatabase.create(
    """
    CREATE TABLE users (
        id INTEGER PRIMARY KEY,
        name TEXT NOT NULL
    )
    """.trimIndent(),
).use { db ->
    db.dataSource.getConnection().use { connection ->
        connection.execute(
            "INSERT INTO users (id, name) VALUES (:id, :name)",
            "id" to 1,
            "name" to "Superman",
        )
        val users = connection.query<User>("SELECT id, name FROM users")
    }
}
```

#### Parameters

schema

:   SQL statements (typically `CREATE TABLE`) executed against the new database before it is handed back. Each statement runs on its own JDBC statement.

## Types
### Companion

```kotlin
object Companion
```

## Properties
### dataSource

```kotlin
val dataSource: DataSource
```

A [`DataSource`](https://docs.oracle.com/en/java/javase/17/docs/api/java.sql/javax/sql/DataSource) handing out connections to the in-memory database. Close each JDBC connection when you are done with it. This data source supports the default settings of no log writer and no login timeout.

## Functions
### close

```kotlin
open override fun close()
```

Releases the keeper connection. New connections share the existing data while any borrower remains open.

# net.samyn.kapper.test
## Types
### InMemoryDatabase

```kotlin
class InMemoryDatabase : AutoCloseable
```

An in-memory SQLite database for testing Kapper-backed code without a server or Docker.
