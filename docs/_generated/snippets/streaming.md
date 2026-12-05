### Streaming

Stream a large result set as a Sequence.

```kotlin
fun firstUserName(connection: Connection): String? =
    connection.withQuerySequence("SELECT name FROM users ORDER BY id", mapper = { it.resultSet.getString("name") }) { names ->
        names.firstOrNull()
    }
```
