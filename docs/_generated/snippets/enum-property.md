### Enum property

Map a VARCHAR column to an enum property.

```kotlin
enum class UserStatus { ACTIVE, INACTIVE }

data class UserStatusRow(val name: String, val status: UserStatus)

fun selectUserStatuses(connection: Connection): List<UserStatusRow> = connection.query<UserStatusRow>("SELECT name, status FROM users")
```
