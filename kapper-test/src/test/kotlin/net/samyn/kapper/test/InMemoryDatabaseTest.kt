package net.samyn.kapper.test

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import net.samyn.kapper.execute
import net.samyn.kapper.query
import org.junit.jupiter.api.Test
import java.io.PrintWriter
import java.io.StringWriter
import java.sql.SQLException
import java.sql.SQLFeatureNotSupportedException

class InMemoryDatabaseTest {
    data class User(val id: Int, val name: String)

    private val createUsers = "CREATE TABLE users (id INTEGER PRIMARY KEY, name TEXT NOT NULL)"

    @Test
    fun `a query round-trips through the datasource`() {
        InMemoryDatabase.create(createUsers).use { db ->
            db.dataSource.getConnection().use { connection ->
                connection.execute(
                    "INSERT INTO users (id, name) VALUES (:id, :name)",
                    "id" to 1,
                    "name" to "Superman",
                ) shouldBe 1

                connection.query<User>("SELECT id, name FROM users") shouldBe
                    listOf(User(1, "Superman"))
            }
        }
    }

    @Test
    fun `data is visible across separate connections`() {
        InMemoryDatabase.create(createUsers).use { db ->
            db.dataSource.getConnection().use { connection ->
                connection.execute(
                    "INSERT INTO users (id, name) VALUES (:id, :name)",
                    "id" to 2,
                    "name" to "Batman",
                )
            }
            // A brand new connection must see rows inserted on the previous one.
            db.dataSource.getConnection().use { connection ->
                connection.query<User>("SELECT id, name FROM users WHERE id = :id", "id" to 2) shouldBe
                    listOf(User(2, "Batman"))
            }
        }
    }

    @Test
    fun `instances do not share data`() {
        InMemoryDatabase.create(createUsers).use { first ->
            InMemoryDatabase.create(createUsers).use { second ->
                first.dataSource.getConnection().use { connection ->
                    connection.execute(
                        "INSERT INTO users (id, name) VALUES (:id, :name)",
                        "id" to 1,
                        "name" to "Superman",
                    )
                }
                second.dataSource.getConnection().use { connection ->
                    connection.query<User>("SELECT id, name FROM users") shouldBe emptyList()
                }
            }
        }
    }

    @Test
    fun `database survives close until the last borrower closes`() {
        InMemoryDatabase.create(createUsers).use { db ->
            db.dataSource.connection.use { borrower ->
                borrower.execute("INSERT INTO users (id, name) VALUES (1, 'Superman')")
                db.close()
                val expected = listOf(User(1, "Superman"))
                borrower.query<User>("SELECT id, name FROM users") shouldBe expected
                db.dataSource.connection.use { connection ->
                    connection.query<User>("SELECT id, name FROM users") shouldBe expected
                }
            }
            // The last borrower closed, so the previous schema no longer exists.
            db.dataSource.getConnection().use { connection ->
                shouldThrow<SQLException> {
                    connection.query<User>("SELECT id, name FROM users")
                }
            }
        }
    }

    @Test
    fun `a failing schema statement throws SQLException`() {
        shouldThrow<SQLException> {
            InMemoryDatabase.create(createUsers, "THIS IS NOT SQL")
        }
    }

    @Test
    fun `datasource plumbing behaves`() {
        InMemoryDatabase.create().use { db ->
            val dataSource = db.dataSource
            dataSource.connection.use { it.isValid(1) shouldBe true }
            dataSource.getConnection("user", "password").use { }
            dataSource.logWriter shouldBe null
            dataSource.loginTimeout shouldBe 0
            dataSource.setLogWriter(null)
            dataSource.setLoginTimeout(0)
            PrintWriter(StringWriter()).use { writer ->
                shouldThrow<SQLFeatureNotSupportedException> { dataSource.setLogWriter(writer) }
            }
            shouldThrow<SQLFeatureNotSupportedException> { dataSource.setLoginTimeout(1) }
            dataSource.logWriter shouldBe null
            dataSource.loginTimeout shouldBe 0
            dataSource.parentLogger shouldBe java.util.logging.Logger.getGlobal()
            dataSource.isWrapperFor(javax.sql.DataSource::class.java) shouldBe true
            dataSource.isWrapperFor(String::class.java) shouldBe false
            dataSource.unwrap(javax.sql.DataSource::class.java) shouldBe dataSource
            shouldThrow<SQLException> { dataSource.unwrap(String::class.java) }
        }
    }
}
