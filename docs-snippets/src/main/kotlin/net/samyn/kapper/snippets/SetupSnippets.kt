package net.samyn.kapper.snippets

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import net.samyn.kapper.KapperMappingException
import net.samyn.kapper.execute
import net.samyn.kapper.query
import net.samyn.kapper.querySingle
import net.samyn.kapper.test.InMemoryDatabase
import javax.sql.DataSource

// region: connection-setup
fun dataSource(
    url: String,
    user: String,
    secret: String,
): HikariDataSource =
    HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = url
            username = user
            password = secret
        },
    )
// endregion

// region: error-handling
fun loadUsers(dataSource: DataSource): List<User> =
    try {
        dataSource.connection.use {
            it.query<User>("SELECT id, name, email, status, created_at FROM users")
        }
    } catch (e: KapperMappingException) {
        // The message names the target class, the columns returned and the mismatch.
        // Add context of your own and let it propagate rather than swallowing it.
        throw KapperMappingException("Could not load users: ${e.message}", e)
    }
// endregion

// region: testing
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
// endregion
