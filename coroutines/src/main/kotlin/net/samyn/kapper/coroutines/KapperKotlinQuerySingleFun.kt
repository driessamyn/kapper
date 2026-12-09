package net.samyn.kapper.coroutines

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.samyn.kapper.Field
import net.samyn.kapper.Kapper
import net.samyn.kapper.KapperResultException
import java.sql.Connection
import java.sql.ResultSet
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KClass
import net.samyn.kapper.querySingle as blockingQuerySingle

/**
 * Execute a SQL query and map the result to a single instance of the specified class, or `null` if no results are found, on the given dispatcher.
 *
 * This is a suspending variant of [net.samyn.kapper.querySingle]: the blocking JDBC work runs inside
 * [context], which defaults to [Dispatchers.IO]. If the supplied context uses the caller's
 * dispatcher, the caller's thread can be blocked.
 *
 * **Example**:
 * ```kotlin
 * val user: User? = connection.querySingle(
 *     sql = "SELECT id, name FROM users WHERE id = :id",
 *     "id" to 1
 * )
 * ```
 *
 * @param sql The SQL query to execute.
 * @param args Optional key-value pairs representing named parameters to substitute into the query.
 * @param context The [CoroutineContext] to run the blocking work on. Defaults to [Dispatchers.IO].
 * @return A single instance of [T] if exactly one result is found, or `null` otherwise.
 * @throws java.sql.SQLException If there's a database error.
 * @throws KapperResultException If the query yields more than one result.
 */
suspend inline fun <reified T : Any> Connection.querySingle(
    sql: String,
    vararg args: Pair<String, Any?>,
    context: CoroutineContext = Dispatchers.IO,
): T? = withContext(context) { this@querySingle.blockingQuerySingle<T>(sql, *args) }

/**
 * Execute a SQL query and map the result to a single instance of the specified class, or `null` if no results are found, on the given dispatcher.
 *
 * This is a suspending variant of [net.samyn.kapper.querySingle]: the blocking JDBC work runs inside
 * [context], which defaults to [Dispatchers.IO]. If the supplied context uses the caller's
 * dispatcher, the caller's thread can be blocked.
 *
 * @param clazz The class to map the result to.
 * @param sql The SQL query to execute.
 * @param args Optional parameters to be substituted in the SQL query during execution.
 * @param context The [CoroutineContext] to run the blocking work on. Defaults to [Dispatchers.IO].
 * @return A single instance of [T] if exactly one result is found, or `null` otherwise.
 * @throws java.sql.SQLException If there's a database error.
 * @throws KapperResultException If the query yields more than one result.
 */
suspend fun <T : Any> Connection.querySingle(
    clazz: KClass<T>,
    sql: String,
    vararg args: Pair<String, Any?>,
    context: CoroutineContext = Dispatchers.IO,
): T? = withContext(context) { Kapper.instance.querySingle(clazz.java, this@querySingle, sql, args.toMap()) }

/**
 * Maps up to one result through [mapper] on [context], which defaults to [Dispatchers.IO].
 * Returns null for an empty result and throws [KapperResultException] if more than one row is returned.
 */
suspend inline fun <reified T : Any> Connection.querySingle(
    sql: String,
    noinline mapper: (ResultSet, Map<String, Field>) -> T,
    vararg args: Pair<String, Any?>,
    context: CoroutineContext = Dispatchers.IO,
): T? = querySingle(T::class, sql, mapper, *args, context = context)

/**
 * Maps up to one result through [mapper] on [context], which defaults to [Dispatchers.IO].
 * Returns null for an empty result and throws [KapperResultException] if more than one row is returned.
 */
suspend fun <T : Any> Connection.querySingle(
    clazz: KClass<T>,
    sql: String,
    mapper: (ResultSet, Map<String, Field>) -> T,
    vararg args: Pair<String, Any?>,
    context: CoroutineContext = Dispatchers.IO,
): T? = withContext(context) { this@querySingle.blockingQuerySingle(clazz, sql, mapper, *args) }
