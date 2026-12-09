package net.samyn.kapper.coroutines

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.samyn.kapper.Kapper
import java.sql.Connection
import kotlin.coroutines.CoroutineContext

/**
 * Execute a SQL statement and return the number of affected rows, on the given dispatcher.
 *
 * This is a suspending variant of [net.samyn.kapper.execute]: the blocking JDBC work runs inside
 * [context], which defaults to [Dispatchers.IO]. If the supplied context uses the caller's
 * dispatcher, the caller's thread can be blocked.
 *
 * **Example**:
 * ```kotlin
 * val rowsAffected = connection.execute(
 *     sql = "UPDATE users SET active = :active WHERE id = :id",
 *     "active" to false,
 *     "id" to 1
 * )
 * ```
 *
 * @param sql The SQL statement to execute.
 * @param args Optional key-value pairs representing named parameters to substitute into the statement.
 * @param context The [CoroutineContext] to run the blocking work on. Defaults to [Dispatchers.IO].
 * @return The number of rows affected by the execution of the SQL statement.
 * @throws java.sql.SQLException If there's a database error.
 */
suspend fun Connection.execute(
    sql: String,
    vararg args: Pair<String, Any?>,
    context: CoroutineContext = Dispatchers.IO,
): Int = withContext(context) { Kapper.instance.execute(this@execute, sql, args.toMap()) }
