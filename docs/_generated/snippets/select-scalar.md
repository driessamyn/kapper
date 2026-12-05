### Select a scalar

Map a single-column result to a scalar type.

```kotlin
fun countUsers(connection: Connection): Long? = connection.querySingleValue<Long>("SELECT COUNT(*) FROM users")
```
