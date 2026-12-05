@file:JvmSynthetic

package net.samyn.kapper.internal

import net.samyn.kapper.Args
import net.samyn.kapper.ConverterRegistry
import net.samyn.kapper.DbFlavour
import net.samyn.kapper.Kapper
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLType

val logger: Logger = LoggerFactory.getLogger("net.samyn.kapper.coroutines.QueryExecution")

fun Connection.executeQuery(
    query: Query,
    args: Args,
    // [fetch size 0 means batching is disabled](https://docs.oracle.com/en/java/javase/17/docs/api/java.sql/java/sql/Statement.html#setFetchSize(int)).
    fetchSize: Int = 0,
    // Resolved by the caller so a single query reads the connection metadata at most once.
    dbFlavour: DbFlavour? = null,
): ResultSet = executeQueryWithRegistry(query, args, fetchSize, dbFlavour, Kapper.converterRegistry)

internal fun Connection.executeQueryWithRegistry(
    query: Query,
    args: Args,
    fetchSize: Int = 0,
    dbFlavour: DbFlavour? = null,
    registry: ConverterRegistry,
): ResultSet {
    val flavour = dbFlavour ?: this.getDbFlavour()
    this.prepareStatement(query.sql).let { stmt ->
        var cleanup: () -> Unit = {}
        try {
            cleanup = args.setParametersWithRegistry(query, stmt, flavour, registry)
            logger.debug("Executing prepared statement for query: {}", stmt)
            stmt.fetchSize = fetchSize
            val rs = stmt.executeQuery()
            cleanup()
            return CloseableResultSet(rs) {
                // cancel the statement when the ResultSet is closed and the statement isn't yet.
                if (!stmt.isClosed) stmt.cancel()
                // close the statement when the ResultSet is closed
                if (!stmt.isClosed) stmt.close()
            }
        } catch (e: Exception) {
            cleanup()
            logger.warn("Failed to execute query: ${query.sql}", e)
            stmt.close()
            throw e
        }
    }
}

private class CloseableResultSet(
    private val resultSet: ResultSet,
    private val onClose: () -> Unit = {},
) : AutoCloseable, ResultSet by resultSet {
    override fun close() {
        resultSet.close()
        onClose()
    }

    override fun updateObject(
        columnIndex: Int,
        x: Any?,
        targetSqlType: SQLType?,
        scaleOrLength: Int,
    ) {
        resultSet.updateObject(columnIndex, x, targetSqlType, scaleOrLength)
    }

    override fun updateObject(
        columnLabel: String?,
        x: Any?,
        targetSqlType: SQLType?,
        scaleOrLength: Int,
    ) {
        resultSet.updateObject(columnLabel, x, targetSqlType, scaleOrLength)
    }

    override fun updateObject(
        columnIndex: Int,
        x: Any?,
        targetSqlType: SQLType?,
    ) {
        resultSet.updateObject(columnIndex, x, targetSqlType)
    }

    override fun updateObject(
        columnLabel: String?,
        x: Any?,
        targetSqlType: SQLType?,
    ) {
        resultSet.updateObject(columnLabel, x, targetSqlType)
    }
}
