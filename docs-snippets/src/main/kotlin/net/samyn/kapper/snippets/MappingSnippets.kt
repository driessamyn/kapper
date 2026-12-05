package net.samyn.kapper.snippets

import net.samyn.kapper.query
import net.samyn.kapper.queryRows
import java.sql.Connection

// region: nullable-column
// email is nullable; a NULL column maps to null.
fun selectNullable(connection: Connection): List<User> = connection.query<User>("SELECT id, name, email, status, created_at FROM users")
// endregion

// region: enum-property
enum class UserStatus { ACTIVE, INACTIVE }

data class UserStatusRow(val name: String, val status: UserStatus)

fun selectUserStatuses(connection: Connection): List<UserStatusRow> = connection.query<UserStatusRow>("SELECT name, status FROM users")
// endregion

// region: jsonb
data class UserPreferences(val preferences: String)

fun selectUserPreferences(connection: Connection): List<UserPreferences> =
    connection.query<UserPreferences>("SELECT preferences FROM users")
// endregion

// region: custom-mapper
fun userNames(connection: Connection): List<String> =
    connection.queryRows("SELECT name FROM users") { row -> row.resultSet.getString("name") }
// endregion
