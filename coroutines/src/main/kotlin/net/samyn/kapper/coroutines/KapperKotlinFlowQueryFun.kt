package net.samyn.kapper.coroutines

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import net.samyn.kapper.Field
import net.samyn.kapper.Kapper
import net.samyn.kapper.KapperQueryException
import net.samyn.kapper.internal.Query
import net.samyn.kapper.internal.automapper.asMappingFunction
import net.samyn.kapper.internal.automapper.forEachMappedRow
import net.samyn.kapper.internal.automapper.genericScalarMappingFunction
import net.samyn.kapper.internal.automapper.validateMapping
import net.samyn.kapper.internal.executeQuery
import net.samyn.kapper.internal.extractFields
import net.samyn.kapper.internal.getDbFlavour
import net.samyn.kapper.internal.logger
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import kotlin.coroutines.CoroutineContext

/**
 * Execute a SQL query and map the results to a Flow of instances of the specified class.
 *
 * This function uses reflection to automatically map the result set columns to the properties of the specified class.
 * For advanced mappings, use the overloaded version with a custom `mapper` function.
 *
 * The flow runs on [context], which defaults to [Dispatchers.IO]. If the supplied context uses
 * the collector's dispatcher, the flow can run on the collector's thread.
 *
 * **Example**:
 * ```kotlin
 * // Assuming we have a data class
 * data class User(val id: Int, val name: String)
 *
 * // Fetch all users where "active" is true
 * val users: Flow<User> = connection.queryAsFlow(
 *     sql = "SELECT id, name FROM users WHERE active = :active",
 *     "active" to true
 * )
 *
 * // Process the user flow and print each user
 * users.collect { println(it) }
 * ```
 *
 * @param sql The SQL query to execute.
 * @param args Optional key-value pairs representing named parameters to substitute into the queryAsFlow.
 * @param context The [CoroutineContext] the flow runs on. Defaults to [Dispatchers.IO]. It must contain no Job.
 * @return The query result as a [Flow] of [T] instances.
 * @throws java.sql.SQLException If there's a database error.
 */
inline fun <reified T : Any> Connection.queryAsFlow(
    sql: String,
    vararg args: Pair<String, Any?>,
    context: CoroutineContext = Dispatchers.IO,
): Flow<T> =
    queryAsFlow(
        sql,
        genericScalarMappingFunction<T>() ?: asMappingFunction(Kapper.mapperRegistry.get(T::class.java)),
        *args,
        context = context,
    )

/**
 * Execute a SQL query and map the results to a Flow of instances of the specified class with a custom mapper.
 *
 * The flow runs on [context], which defaults to [Dispatchers.IO]. If the supplied context uses
 * the collector's dispatcher, the flow can run on the collector's thread.
 *
 * The mapper must return values detached from the [ResultSet]: the flow can read ahead of the
 * collector, so row-bound resources (streams, blobs) may already be invalid by the time the
 * collector receives the value.
 *
 * **Example**:
 * ```kotlin
 * val users: Flow<User> = connection.queryAsFlow(
 *     sql = "SELECT id, name FROM users",
 *     mapper = { resultSet, _ ->
 *         User(
 *             id = resultSet.getInt("id"),
 *             name = resultSet.getString("name")
 *         )
 *     }
 * )
 * users.collect { println(it) }
 * ```
 *
 * @param sql The SQL query to execute.
 * @param mapper Custom mapping function to transform the [ResultSet] into the target class.
 * @param args Optional parameters to be substituted in the SQL queryAsFlow during execution.
 * @param fetchSize The number of rows to fetch from the database at a time. Default is 1000. This means the statement can be cancelled (and the DB driver supports it) if the flow is cancelled.
 * @param context The [CoroutineContext] the flow runs on. Defaults to [Dispatchers.IO]. It must contain no Job.
 * @return The query result as a [Flow] of [T] instances.
 * @throws KapperQueryException If there's a database error.
 */
inline fun <reified T : Any> Connection.queryAsFlow(
    sql: String,
    noinline mapper: (ResultSet, Map<String, Field>) -> T,
    vararg args: Pair<String, Any?>,
    fetchSize: Int = 1000,
    context: CoroutineContext = Dispatchers.IO,
): Flow<T> {
    require(sql.isNotBlank()) { "SQL query cannot be empty or blank" }
    return queryFlow(this, Query(sql), args.toMap(), fetchSize, mapper, sql, context)
}

// extracted to get around to bug in Kover:
//  https://github.com/Kotlin/kotlinx-kover/issues/734
//  refactor when issue fixed.

/**
 * Builds the [Flow] behind `queryAsFlow`. The context must contain no Job.
 *
 * The flow runs on [context], which defaults to [Dispatchers.IO]. If the supplied context uses
 * the collector's dispatcher, the flow can run on the collector's thread.
 *
 * The mapper must return values detached from the [ResultSet]: the flow can read ahead of the
 * collector, so row-bound resources (streams, blobs) may already be invalid by the time the
 * collector receives the value.
 */
fun <T : Any> queryFlow(
    connection: Connection,
    query: Query,
    args: Map<String, Any?>,
    fetchSize: Int,
    mapper: (ResultSet, Map<String, Field>) -> T,
    sql: String,
    context: CoroutineContext = Dispatchers.IO,
): Flow<T> =
    flow {
        // The query is executed lazily, when the flow is collected. If the flow is never
        // collected, no statement or result set is opened. Closing the result set also cancels
        // and closes the underlying statement (see `Connection.executeQuery`).
        connection.executeQuery(query, args, fetchSize).use { rs ->
            try {
                val fields = rs.extractFields(connection.getDbFlavour()).also { rs.validateMapping(mapper, it) }
                rs.forEachMappedRow(fields, mapper) { emit(it) }
            } catch (e: CancellationException) {
                logger.info("Query results processing cancelled: ${e.message}")
                throw e
            } catch (e: SQLException) {
                "Error executing query: $sql".also {
                    logger.warn(it, e)
                    throw KapperQueryException(it, e)
                }
            }
        }
    }.flowOn(context)

// Retained for binary compatibility: clients compiled against the previous version call the
// six-argument form, and a default-valued parameter does not preserve that JVM signature.
fun <T : Any> queryFlow(
    connection: Connection,
    query: Query,
    args: Map<String, Any?>,
    fetchSize: Int,
    mapper: (ResultSet, Map<String, Field>) -> T,
    sql: String,
): Flow<T> = queryFlow(connection, query, args, fetchSize, mapper, sql, Dispatchers.IO)
