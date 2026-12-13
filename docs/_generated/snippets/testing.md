### Testing

Use the in-memory SQLite harness in tests. Add net.samyn:kapper-test as a testImplementation dependency, using the same Kapper version.

```kotlin
fun userRoundTrip() {
    data class User(val id: Int, val name: String)

    InMemoryDatabase.create(
        """
        CREATE TABLE users (
            id INTEGER PRIMARY KEY,
            name TEXT NOT NULL
        )
        """.trimIndent(),
    ).use { database ->
        database.dataSource.getConnection().use { connection ->
            connection.execute(
                "INSERT INTO users (id, name) VALUES (:id, :name)",
                "id" to 1,
                "name" to "Superman",
            )
            val user: User? =
                connection.querySingle<User>(
                    "SELECT id, name FROM users WHERE name = :name",
                    "name" to "Superman",
                )
            check(user == User(1, "Superman"))
        }
    }
}
```
