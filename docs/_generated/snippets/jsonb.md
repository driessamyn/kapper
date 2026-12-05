### jsonb column

Map a PostgreSQL jsonb column to String.

```kotlin
data class UserPreferences(val preferences: String)

fun selectUserPreferences(connection: Connection): List<UserPreferences> =
    connection.query<UserPreferences>("SELECT preferences FROM users")
```
