package net.samyn.kapper.test

import java.io.PrintWriter
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.sql.SQLFeatureNotSupportedException
import java.util.UUID
import javax.sql.DataSource

/**
 * An in-memory SQLite database for testing Kapper-backed code without a server or Docker.
 *
 * This is test tooling: it exists so a test (or an agent verifying Kapper usage) can create a
 * schema, run real SQL, and see results in seconds. Do not use it as an application database.
 *
 * The database is shared by every [dataSource] connection, so schema and data created on one
 * connection are visible on the next. SQLite discards the data after both the keeper and every borrowed connection close.
 *
 * **Example**:
 * ```kotlin
 * import net.samyn.kapper.execute
 * import net.samyn.kapper.query
 * import net.samyn.kapper.test.InMemoryDatabase
 *
 * data class User(val id: Int, val name: String)
 *
 * fun readUsers(): List<User> =
 *     InMemoryDatabase.create(
 *         """
 *         CREATE TABLE users (
 *             id INTEGER PRIMARY KEY,
 *             name TEXT NOT NULL
 *         )
 *         """.trimIndent(),
 *     ).use { db ->
 *         db.dataSource.getConnection().use { connection ->
 *             connection.execute(
 *                 "INSERT INTO users (id, name) VALUES (:id, :name)",
 *                 "id" to 1,
 *                 "name" to "Superman",
 *             )
 *             connection.query<User>("SELECT id, name FROM users")
 *         }
 *     }
 * ```
 *
 * @param schema SQL statements (typically `CREATE TABLE`) executed against the new database
 * before it is handed back. Each statement runs on its own JDBC statement.
 */
class InMemoryDatabase private constructor(
    private val keeper: Connection,
    private val url: String,
) : AutoCloseable {
    /**
     * A [DataSource] handing out connections to the in-memory database.
     * Close each JDBC connection when you are done with it. This data source supports
     * the default settings of no log writer and no login timeout.
     */
    val dataSource: DataSource = DriverManagerDataSource(url)

    /**
     * Releases the keeper connection. New connections share the existing data while any borrower remains open.
     */
    override fun close() {
        keeper.close()
    }

    companion object {
        /**
         * Creates a fresh, empty in-memory database and runs [schema] against it.
         *
         * @throws java.sql.SQLException if a schema statement fails; the database is discarded
         * and nothing leaks.
         */
        fun create(vararg schema: String): InMemoryDatabase {
            // A unique name gives every instance its own database, so tests running in the same
            // JVM never see each other's data. `mode=memory` keeps it out of the filesystem and
            // `cache=shared` makes it visible to every connection with the same URL.
            val url = "jdbc:sqlite:file:kapper-test-${UUID.randomUUID()}?mode=memory&cache=shared"
            val keeper = DriverManager.getConnection(url)
            try {
                for (ddl in schema) {
                    keeper.createStatement().use { statement ->
                        statement.execute(ddl)
                    }
                }
            } catch (e: Exception) {
                keeper.close()
                throw e
            }
            return InMemoryDatabase(keeper, url)
        }
    }
}

/**
 * The smallest possible [DataSource]: every connection is a fresh [DriverManager] connection
 * to a fixed URL. No pooling, no wrapping — what you ask for is what you get.
 */
private class DriverManagerDataSource(private val url: String) : DataSource {
    override fun getConnection(): Connection = DriverManager.getConnection(url)

    override fun getConnection(
        username: String?,
        password: String?,
    ): Connection = getConnection()

    override fun getLogWriter(): PrintWriter? = null

    override fun setLogWriter(out: PrintWriter?) {
        if (out != null) throw SQLFeatureNotSupportedException("The in-memory SQLite data source does not support a log writer.")
    }

    override fun getLoginTimeout() = 0

    override fun setLoginTimeout(seconds: Int) {
        if (seconds != 0) throw SQLFeatureNotSupportedException("The in-memory SQLite data source does not support a login timeout.")
    }

    override fun getParentLogger() = java.util.logging.Logger.getGlobal()

    override fun <T : Any> unwrap(iface: Class<T>): T =
        if (isWrapperFor(iface)) iface.cast(this) else throw SQLException("$iface is not a wrapper for this DataSource")

    override fun isWrapperFor(iface: Class<*>): Boolean = iface.isInstance(this)
}
