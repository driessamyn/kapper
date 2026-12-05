package net.samyn.kapper

import net.samyn.kapper.internal.Query
import net.samyn.kapper.internal.executeQuery
import net.samyn.kapper.internal.getDbFlavour
import net.samyn.kapper.internal.setParameters
import java.sql.Connection
import java.sql.ResultSet
import java.sql.Statement

/** A view of the current JDBC row. Read its values before the mapper returns. */
class Row internal constructor(val resultSet: ResultSet) {
    operator fun get(label: String): Any? = resultSet.getObject(label)

    fun <T> get(
        label: String,
        type: Class<T>,
    ): T? = resultSet.getObject(label, type)
}

/** Maps each row through a lightweight JDBC view. */
fun <T : Any> Connection.queryRows(
    sql: String,
    vararg args: Pair<String, Any?>,
    mapper: (Row) -> T,
): List<T> = withQuerySequence(sql, *args, mapper = mapper) { it.toList() }

/** Consume the lazy sequence inside [consume]. Returning or throwing closes the cursor and statement. */
fun <T : Any, R> Connection.withQuerySequence(
    sql: String,
    vararg args: Pair<String, Any?>,
    mapper: (Row) -> T,
    consume: (Sequence<T>) -> R,
): R = withQuerySequence(sql, *args, fetchSize = 0, mapper = mapper, consume = consume)

/**
 * Consume rows with a driver fetch-size hint. PostgreSQL requires an open transaction
 * with auto-commit disabled to fetch through a cursor.
 */
fun <T : Any, R> Connection.withQuerySequence(
    sql: String,
    vararg args: Pair<String, Any?>,
    fetchSize: Int,
    mapper: (Row) -> T,
    consume: (Sequence<T>) -> R,
): R =
    executeQuery(Query(sql), args.toMap(), fetchSize).use { rs ->
        val row = Row(rs)
        consume(generateSequence { if (rs.next()) mapper(row) else null }.constrainOnce())
    }

/** Executes an insert using the JDBC driver's generated-keys result set. */
fun <T : Any> Connection.executeGeneratedKeys(
    sql: String,
    vararg args: Pair<String, Any?>,
    mapper: (Row) -> T,
): List<T> {
    val query = Query(sql)
    prepareStatement(query.sql, Statement.RETURN_GENERATED_KEYS).use { statement ->
        val cleanup = args.toMap().setParameters(query, statement, getDbFlavour())
        try {
            statement.executeUpdate()
            return statement.generatedKeys.use { keys ->
                val row = Row(keys)
                buildList { while (keys.next()) add(mapper(row)) }
            }
        } finally {
            cleanup()
        }
    }
}

/** Executes batches of at most [batchSize] elements and returns the JDBC counts in input order. */
fun <T : Any> Connection.executeAll(
    sql: String,
    objects: Iterable<T>,
    batchSize: Int,
    vararg args: ArgMapper<T>,
): LongArray {
    require(batchSize > 0) { "batchSize must be positive" }
    val query = Query(sql)
    val flavour = getDbFlavour()
    val parameters = args.toMap()
    return prepareStatement(query.sql).use { statement ->
        val counts = mutableListOf<Long>()
        for (chunk in objects.asSequence().chunked(batchSize)) {
            val cleanups = mutableListOf<() -> Unit>()
            try {
                for (obj in chunk) {
                    cleanups.add(parameters.setParameters(query.tokens, statement, obj, flavour))
                    statement.addBatch()
                }
                statement.executeLargeBatch().forEach(counts::add)
            } finally {
                cleanups.forEach { it() }
            }
        }
        counts.toLongArray()
    }
}
