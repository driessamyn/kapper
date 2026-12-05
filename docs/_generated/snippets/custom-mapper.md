### Custom mapper

Map a row by hand with the Row abstraction.

```kotlin
fun userNames(connection: Connection): List<String> =
    connection.queryRows("SELECT name FROM users") { row -> row.resultSet.getString("name") }
```
