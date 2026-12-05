package net.samyn.kapper

import net.samyn.kapper.internal.KapperImpl
import net.samyn.kapper.internal.automapper.asMappingFunction
import net.samyn.kapper.internal.logger
import java.sql.Connection
import java.sql.ResultSet

typealias Args = Map<String, Any?>

/**
 * Type alias for mapping functions from an object to SQL parameter values.
 */
typealias ArgMapper<T> = Pair<String, (T) -> Any?>

/**
 * Kapper API interface for executing SQL statements and queries.
 * Used in cases where the extension methods cannot be used or are not preferred.
 */
interface Kapper {
    companion object {
        /**
         * Create a new instance of the Kapper.
         *
         * @return A new instance of [Kapper].
         */
        @JvmStatic
        fun createInstance(): Kapper = KapperImpl()

        /** Creates an isolated instance using the given converters and validation settings. */
        @JvmStatic
        @JvmOverloads
        fun createInstance(
            strict: Boolean,
            converterRegistry: ConverterRegistry = ConverterRegistry(),
        ): Kapper = KapperImpl(converterRegistry = converterRegistry, strict = strict)

        /** Converters used by the singleton and the Connection extension functions. */
        val converterRegistry: ConverterRegistry = ConverterRegistry()

        /**
         * Singleton instance of the Kapper.
         */
        @JvmStatic
        val instance: Kapper by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            KapperImpl(converterRegistry = converterRegistry)
        }.also { logger.info("Kapper instance created") }

        @JvmStatic
        val mapperRegistry: MapperRegistry = MapperRegistry()
    }

    /** The converter registry for this instance. */
    val converterRegistry: ConverterRegistry
        get() = Companion.converterRegistry

    /**
     * Execute a SQL query and map the results to a list of instances of the specified class.
     *
     * @param clazz The class to map the results to.
     * @param connection The SQL connection to use.
     * @param sql The SQL query to execute.
     * @param args Optional parameters to be substituted in the SQL query during execution. Parameter substitution is based on the Map keys.
     * @return The query result as a list of [T] instances.
     */
    fun <T : Any> query(
        clazz: Class<T>,
        connection: Connection,
        sql: String,
        args: Args,
    ): List<T> {
        val mapper =
            try {
                resolveMapper(clazz)
            } catch (e: Exception) {
                logger.error("Error creating instance of $clazz", e)
                throw KapperMappingException("Error creating mapper for $clazz: ${e.message ?: e.toString()}", e)
            }
        return query(clazz, connection, sql, asMappingFunction(mapper), args.toMap())
    }

    /**
     * Execute a SQL query and map the results to a list of instances of the specified class.
     *
     * @param clazz The class to map the results to.
     * @param connection The SQL connection to use.
     * @param sql The SQL query to execute.
     * @param mapper Optional mapping function to map the [ResultSet] to the target class.
     * @param args Optional parameters to be substituted in the SQL query during execution. Parameter substitution is based on the Map keys.
     * @return The query result as a list of [T] instances.
     */
    fun <T : Any> query(
        clazz: Class<T>,
        connection: Connection,
        sql: String,
        mapper: (ResultSet, Map<String, Field>) -> T,
        args: Args,
    ): List<T>

    /**
     * Execute a SQL query and map the result to a single instance of the specified class, or null of no results found.
     *
     * @param clazz The class to map the result to.
     * @param connection The SQL connection to use.
     * @param sql The SQL query to execute.
     * @param args Optional parameters to be substituted in the SQL query during execution. Parameter substitution is based on the Map keys.
     * @return Returns a single result or `null` if no results are found. Throws an exception if more than one result is present.
     */
    fun <T : Any> querySingle(
        clazz: Class<T>,
        connection: Connection,
        sql: String,
        args: Map<String, Any?>,
    ): T? {
        val mapper =
            try {
                resolveMapper(clazz)
            } catch (e: Exception) {
                logger.error("Error creating instance of $clazz", e)
                throw KapperMappingException("Error creating auto-mapper for $clazz: ${e.message ?: e.toString()}", e)
            }
        return querySingle(clazz, connection, sql, asMappingFunction(mapper), args.toMap())
    }

    /**
     * Execute a SQL query and map the result to a single instance of the specified class, or null of no results found.
     *
     * @param clazz The class to map the result to.
     * @param connection The SQL connection to use.
     * @param sql The SQL query to execute.
     * @param mapper Optional mapping function to map the [ResultSet] to the target class.
     * @param args Optional parameters to be substituted in the SQL query during execution. Parameter substitution is based on the Map keys.
     * @return Returns a single result or `null` if no results are found. Throws an exception if more than one result is present.
     */
    fun <T : Any> querySingle(
        clazz: Class<T>,
        connection: Connection,
        sql: String,
        mapper: (ResultSet, Map<String, Field>) -> T,
        args: Args,
    ): T?

    /**
     * Execute a SQL statement and return the number of affected rows.
     *
     * @param connection The SQL connection to use.
     * @param sql The SQL statement to execute.
     * @param args Optional parameters to be substituted in the SQL statement. Parameter substitution is based on the Map keys.
     * @return The number of rows affected by the statement.
     */
    fun execute(
        connection: Connection,
        sql: String,
        args: Args,
    ): Int

    /**
     * Execute a SQL statement using an object and argument mapper functions to specify the query arguments.
     *
     * @param T The type of the object used to provide values for the SQL statement.
     * @param connection The SQL connection to use.
     * @param sql The SQL statement to execute.
     * @param obj The object containing the values to be used in the SQL statement.
     * @param args A map where the keys are the names of the parameters in the SQL statement, and the values are functions that extract the corresponding values from the object.
     * @return The number of rows affected by the execution of the SQL statement.
     */
    fun <T : Any> execute(
        clazz: Class<T>,
        connection: Connection,
        sql: String,
        obj: T,
        args: Map<String, (T) -> Any?>,
    ): Int

    /**
     * Execute a SQL statement using an object and argument mapper functions to specify the query arguments.
     *
     * @param T The type of the object used to provide values for the SQL statement.
     * @param connection The SQL connection to use.
     * @param sql The SQL statement to execute.
     * @param objects The objects containing the values to be used in the SQL statement.
     * @param args A map where the keys are the names of the parameters in the SQL statement, and the values are functions that extract the corresponding values from the object.
     * @return The number of rows affected by each execution in the batch.
     */
    fun <T : Any> executeAll(
        clazz: Class<T>,
        connection: Connection,
        sql: String,
        objects: Iterable<T>,
        args: Map<String, (T) -> Any?>,
    ): IntArray

    /**
     * Execute a SQL statement with a RETURNING clause and map the results to a list of instances of the specified class.
     *
     * @param clazz The class to map the results to.
     * @param connection The SQL connection to use.
     * @param sql The SQL statement to execute, including a RETURNING clause.
     * @param args Optional parameters to be substituted in the SQL statement. Parameter substitution is based on the Map keys.
     * @return The rows returned by the RETURNING clause as a list of [T] instances.
     */
    fun <T : Any> executeReturning(
        clazz: Class<T>,
        connection: Connection,
        sql: String,
        args: Args,
    ): List<T> {
        val mapper =
            try {
                resolveMapper(clazz)
            } catch (e: Exception) {
                logger.error("Error creating instance of $clazz", e)
                throw KapperMappingException("Error creating mapper for $clazz: ${e.message ?: e.toString()}", e)
            }
        return executeReturning(clazz, connection, sql, asMappingFunction(mapper), args)
    }

    /**
     * Execute a SQL statement with a RETURNING clause and map the results to a list of instances of the specified class.
     *
     * @param clazz The class to map the results to.
     * @param connection The SQL connection to use.
     * @param sql The SQL statement to execute, including a RETURNING clause.
     * @param mapper Mapping function to map the [ResultSet] to the target class.
     * @param args Optional parameters to be substituted in the SQL statement. Parameter substitution is based on the Map keys.
     * @return The rows returned by the RETURNING clause as a list of [T] instances.
     */
    fun <T : Any> executeReturning(
        clazz: Class<T>,
        connection: Connection,
        sql: String,
        mapper: (ResultSet, Map<String, Field>) -> T,
        args: Args,
    ): List<T>

    /**
     * Execute a SQL statement with a RETURNING clause using an object and argument mapper functions,
     * and map the results to a list of instances of the specified class.
     *
     * The argument object type [A] and the returned row type [R] are intentionally separate,
     * allowing patterns such as passing a `CreateFoo` request and receiving a `Foo` result.
     *
     * @param R The type to map the results to.
     * @param A The type of the object used to provide parameter values.
     * @param clazz The class to map the results to.
     * @param connection The SQL connection to use.
     * @param sql The SQL statement to execute, including a RETURNING clause.
     * @param obj The object containing the values to be used in the SQL statement.
     * @param args A map where the keys are the names of the parameters in the SQL statement, and the values are functions that extract the corresponding values from the object.
     * @return The rows returned by the RETURNING clause as a list of [R] instances.
     */
    fun <R : Any, A : Any> executeReturning(
        clazz: Class<R>,
        connection: Connection,
        sql: String,
        obj: A,
        args: Map<String, (A) -> Any?>,
    ): List<R> {
        val mapper =
            try {
                resolveMapper(clazz)
            } catch (e: Exception) {
                logger.error("Error creating instance of $clazz", e)
                throw KapperMappingException("Error creating auto-mapper for $clazz: ${e.message ?: e.toString()}", e)
            }
        return executeReturning(clazz, connection, sql, asMappingFunction(mapper), obj, args)
    }

    /**
     * Execute a SQL statement with a RETURNING clause using an object and argument mapper functions,
     * and map the results to a list of instances of the specified class.
     *
     * The argument object type [A] and the returned row type [R] are intentionally separate,
     * allowing patterns such as passing a `CreateFoo` request and receiving a `Foo` result.
     *
     * @param R The type to map the results to.
     * @param A The type of the object used to provide parameter values.
     * @param clazz The class to map the results to.
     * @param connection The SQL connection to use.
     * @param sql The SQL statement to execute, including a RETURNING clause.
     * @param mapper Mapping function to map the [ResultSet] to the target class.
     * @param obj The object containing the values to be used in the SQL statement.
     * @param args A map where the keys are the names of the parameters in the SQL statement, and the values are functions that extract the corresponding values from the object.
     * @return The rows returned by the RETURNING clause as a list of [R] instances.
     */
    fun <R : Any, A : Any> executeReturning(
        clazz: Class<R>,
        connection: Connection,
        sql: String,
        mapper: (ResultSet, Map<String, Field>) -> R,
        obj: A,
        args: Map<String, (A) -> Any?>,
    ): List<R>
}

private fun <T : Any> Kapper.resolveMapper(clazz: Class<T>): Mapper<T> =
    if (this is KapperImpl) autoMapper(clazz) else Kapper.mapperRegistry.get(clazz)
