@file:JvmSynthetic

package net.samyn.kapper.internal.automapper

import net.samyn.kapper.ConverterRegistry
import net.samyn.kapper.DbFlavour
import net.samyn.kapper.Field
import net.samyn.kapper.Kapper
import net.samyn.kapper.KapperUnsupportedOperationException
import net.samyn.kapper.internal.JdbcArrayValue
import net.samyn.kapper.internal.VendorValue
import net.samyn.kapper.internal.jdbcParameterValue
import net.samyn.kapper.internal.parseVector
import net.samyn.kapper.internal.unsupportedJdbcType
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.sql.JDBCType
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLFeatureNotSupportedException
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.UUID
import kotlin.reflect.KClass

fun interface SQLTypesConverter {
    fun convert(
        field: Field,
        resultSet: ResultSet,
    ): Any?
}

private val BINARY_TYPES = listOf(JDBCType.BINARY, JDBCType.BLOB, JDBCType.LONGVARBINARY, JDBCType.VARBINARY)
private val BOOLEAN_TYPES = listOf(JDBCType.BIT, JDBCType.BOOLEAN)
private val CHAR_TYPES = listOf(JDBCType.CHAR)
private val STRING_TYPES =
    listOf(
        JDBCType.CLOB, JDBCType.LONGNVARCHAR, JDBCType.LONGVARCHAR,
        JDBCType.NCHAR, JDBCType.NCLOB, JDBCType.NVARCHAR, JDBCType.ROWID, JDBCType.SQLXML, JDBCType.VARCHAR,
    )
private val DATE_TYPES = listOf(JDBCType.DATE)
private val DECIMAL_TYPES = listOf(JDBCType.DECIMAL, JDBCType.NUMERIC)
private val FLOAT_TYPES = listOf(JDBCType.FLOAT, JDBCType.REAL)
private val INTEGER_TYPES = listOf(JDBCType.INTEGER, JDBCType.SMALLINT, JDBCType.TINYINT)
private val TIME_TYPES = listOf(JDBCType.TIME, JDBCType.TIME_WITH_TIMEZONE)
private val TIMESTAMP_TYPES = listOf(JDBCType.TIMESTAMP, JDBCType.TIMESTAMP_WITH_TIMEZONE)

val sqlTypesConverter: SQLTypesConverter
    get() = sqlTypesConverter(Kapper.converterRegistry)

internal fun sqlTypesConverter(registry: ConverterRegistry): SQLTypesConverter =
    SQLTypesConverter { field, resultSet ->
        when (field.type) {
            JDBCType.ARRAY ->
                if (registry.hasScopedReaders()) {
                    readArray(resultSet, field.columnIndex) { sqlArray, elements ->
                        val elementTypeName =
                            try {
                                sqlArray.baseTypeName
                            } catch (_: SQLFeatureNotSupportedException) {
                                null
                            }
                        JdbcArrayValue(elements, elementTypeName)
                    }
                } else {
                    convertArray(resultSet, field.columnIndex)
                }
            JDBCType.BIGINT -> resultSet.getNullableLong(field.columnIndex)
            in BINARY_TYPES -> resultSet.getBytes(field.columnIndex)

            in BOOLEAN_TYPES -> resultSet.getNullableBoolean(field.columnIndex)
            in CHAR_TYPES -> resultSet.getString(field.columnIndex)?.toCharArray()

            in STRING_TYPES -> resultSet.getString(field.columnIndex)

            in DATE_TYPES -> convertDate(resultSet, field.columnIndex, field.dbFlavour)

            in DECIMAL_TYPES -> convertDecimal(resultSet, field.columnIndex, field.dbFlavour)

            in FLOAT_TYPES -> resultSet.getNullableFloat(field.columnIndex)

            JDBCType.DOUBLE ->
                resultSet.getNullableDouble(field.columnIndex)

            in INTEGER_TYPES -> resultSet.getNullableInt(field.columnIndex)

            JDBCType.JAVA_OBJECT,
            -> resultSet.getObject(field.columnIndex)

            in TIME_TYPES ->
                if (field.dbFlavour == DbFlavour.POSTGRESQL && field.typeName.equals("time", ignoreCase = true)) {
                    resultSet.getObject(field.columnIndex, LocalTime::class.java)
                } else {
                    convertTime(resultSet, field.columnIndex, field.dbFlavour)
                }

            in TIMESTAMP_TYPES -> convertTimestamp(resultSet, field.columnIndex, field.typeName)

            // includes: DATALINK, DISTINCT, OTHER, REF, REF_CURSOR, STRUCT, NULL
            else -> {
                // use name if type is
                when (field.typeName.lowercase()) {
                    "uuid" -> resultSet.getString(field.columnIndex)?.let { UUID.fromString(it) }
                    "json", "jsonb" -> resultSet.getString(field.columnIndex)
                    "vector" -> resultSet.getString(field.columnIndex)?.let(::parseVector)
                    // oracle types
                    "binary_float" -> resultSet.getNullableFloat(field.columnIndex)
                    "binary_double" -> resultSet.getNullableDouble(field.columnIndex)
                    else ->
                        when {
                            field.type == JDBCType.NULL -> null
                            registry.handles(field.typeName) -> resultSet.getObject(field.columnIndex)?.let { VendorValue(it, field) }
                            else -> throw unsupportedJdbcType(field)
                        }
                }
            }
        }
    }

/**
 * Returns the value of the specified column as an [Boolean], or `null` if the value is SQL `NULL`.
 *
 * NOTE: this does not align with general JDBC logic, which means NULL values are returned as 0.
 * However, for the auto-mapper this seems more intuitive.
 * This change will be documented in the user docs.
 */
fun ResultSet.getNullableBoolean(columnIndex: Int): Boolean? {
    val dbValue = getBoolean(columnIndex)
    if (wasNull()) {
        return null
    }
    return dbValue
}

/**
 * Returns the value of the specified column as an [Int], or `null` if the value is SQL `NULL`.
 *
 * NOTE: this does not align with general JDBC logic, which means NULL values are returned as 0.
 * However, for the auto-mapper this seems more intuitive.
 * This change will be documented in the user docs.
 */
fun ResultSet.getNullableInt(columnIndex: Int): Int? {
    val dbValue = getInt(columnIndex)
    if (wasNull()) {
        return null
    }
    return dbValue
}

/**
 * Returns the value of the specified column as an [Long], or `null` if the value is SQL `NULL`.
 *
 * NOTE: this does not align with general JDBC logic, which means NULL values are returned as 0.
 * However, for the auto-mapper this seems more intuitive.
 * This change will be documented in the user docs.
 */
fun ResultSet.getNullableLong(columnIndex: Int): Long? {
    val dbValue = getLong(columnIndex)
    if (wasNull()) {
        return null
    }
    return dbValue
}

/**
 * Returns the value of the specified column as an [Float], or `null` if the value is SQL `NULL`.
 *
 * NOTE: this does not align with general JDBC logic, which means NULL values are returned as 0.
 * However, for the auto-mapper this seems more intuitive.
 * This change will be documented in the user docs.
 */
fun ResultSet.getNullableFloat(columnIndex: Int): Float? {
    val dbValue = getFloat(columnIndex)
    if (wasNull()) {
        return null
    }
    return dbValue
}

/**
 * Returns the value of the specified column as an [Double], or `null` if the value is SQL `NULL`.
 *
 * NOTE: this does not align with general JDBC logic, which means NULL values are returned as 0.
 * However, for the auto-mapper this seems more intuitive.
 * This change will be documented in the user docs.
 */
fun ResultSet.getNullableDouble(columnIndex: Int): Double? {
    val dbValue = getDouble(columnIndex)
    if (wasNull()) {
        return null
    }
    return dbValue
}

fun convertArray(
    resultSet: ResultSet,
    fieldIndex: Int,
): List<*>? = readArray(resultSet, fieldIndex) { _, elements -> elements }

private inline fun <T> readArray(
    resultSet: ResultSet,
    fieldIndex: Int,
    mapped: (java.sql.Array, List<*>) -> T,
): T? {
    val sqlArray = resultSet.getArray(fieldIndex) ?: return null
    try {
        val javaArray = sqlArray.array ?: return null
        val elements =
            when (javaArray) {
                is Array<*> -> javaArray.toList()
                is IntArray -> javaArray.toList()
                is LongArray -> javaArray.toList()
                is ShortArray -> javaArray.toList()
                is DoubleArray -> javaArray.toList()
                is FloatArray -> javaArray.toList()
                is BooleanArray -> javaArray.toList()
                is ByteArray -> javaArray.toList()
                is CharArray -> javaArray.toList()
                else ->
                    throw KapperUnsupportedOperationException(
                        "Unsupported array element type: ${javaArray::class.simpleName}",
                    )
            }
        return mapped(sqlArray, elements)
    } finally {
        sqlArray.free()
    }
}

fun convertTime(
    resultSet: ResultSet,
    fieldIndex: Int,
    dbFlavour: DbFlavour,
): LocalTime? =
    when (dbFlavour) {
        // DuckDB's JDBC driver stores TIME in UTC; using getTime() with the default
        // calendar applies a timezone offset. Reading as String avoids this.
        DbFlavour.DUCKDB -> resultSet.getString(fieldIndex)?.let { LocalTime.parse(it) }
        else -> resultSet.getTime(fieldIndex)?.toLocalTime()
    }

fun convertDecimal(
    resultSet: ResultSet,
    fieldIndex: Int,
    dbFlavour: DbFlavour,
): BigDecimal? =
    when (dbFlavour) {
        DbFlavour.SQLITE -> {
            // SQLite stores NUMERIC/DECIMAL as floating point internally.
            // Using getBigDecimal() would convert from double, introducing precision artifacts.
            // Instead, read as String and construct BigDecimal to preserve the stored value.
            resultSet.getString(fieldIndex)?.let { BigDecimal(it) }
        }
        else -> resultSet.getBigDecimal(fieldIndex)
    }

fun convertTimestamp(
    resultSet: ResultSet,
    fieldIndex: Int,
    sqlTypeName: String,
): Any? =
    when (sqlTypeName.uppercase()) {
        "DATE" -> {
            resultSet.getTimestamp(fieldIndex)?.toLocalDateTime()
        }
        else -> resultSet.getTimestamp(fieldIndex)?.toInstant()
    }

private val NOOP: () -> Unit = {}

/**
 * Sets a parameter on the PreparedStatement and returns a cleanup function.
 *
 * For array parameters, the cleanup function calls [java.sql.Array.free] on the created array.
 * Per the JDBC spec, Array.free() must not be called until after statement execution
 * (executeQuery/executeUpdate/executeBatch), because the driver may defer reading
 * the array data until that point.
 *
 * @return a cleanup function to invoke after statement execution. No-op for non-array types.
 */
fun PreparedStatement.setParameter(
    index: Int,
    value: Any?,
    dbFlavour: DbFlavour,
): () -> Unit {
    return setJdbcParameter(index, jdbcParameterValue(value, Kapper.converterRegistry), dbFlavour)
}

internal fun PreparedStatement.setJdbcParameter(
    index: Int,
    value: Any?,
    dbFlavour: DbFlavour,
): () -> Unit {
    when (value) {
        is OffsetDateTime, is OffsetTime ->
            if (dbFlavour == DbFlavour.SQLITE) setString(index, value.toString()) else setObject(index, value)
        is Byte -> setByte(index, value)
        is Short -> setShort(index, value)
        is Int -> setInt(index, value)
        is Long -> setLong(index, value)
        is Float -> setFloat(index, value)
        is Double -> setDouble(index, value)
        is BigDecimal -> setBigDecimal(index, value)
        is Char -> setString(index, value.toString())
        is String -> setString(index, value)
        is ByteArray -> setBytes(index, value)
        is Boolean ->
            when (dbFlavour) {
                DbFlavour.ORACLE -> setInt(index, if (value) 1 else 0)
                else -> setBoolean(index, value)
            }
        is UUID ->
            when (dbFlavour) {
                DbFlavour.MYSQL -> setString(index, value.toString())
                DbFlavour.ORACLE -> setBytes(index, value.toBytes())
                // Firebird stores UUIDs as CHAR(36), and its driver does not
                // convert a java.util.UUID to CHAR, so bind it as a string.
                DbFlavour.FIREBIRD -> setString(index, value.toString())
                else -> setObject(index, value)
            }
        is Instant -> setTimestamp(index, Timestamp.from(value))
        is Date -> setDate(index, java.sql.Date(value.time))
        is LocalDate -> setDate(index, java.sql.Date.valueOf(value))
        is LocalDateTime -> setTimestamp(index, Timestamp.from(value.atZone(java.time.ZoneOffset.systemDefault()).toInstant()))
        is LocalTime ->
            when (dbFlavour) {
                // DuckDB's JDBC driver applies a timezone offset with setTime/getTime
                // and does not support setObject with Types.TIME;
                // using setString preserves the intended value.
                DbFlavour.DUCKDB -> setString(index, value.toString())
                DbFlavour.POSTGRESQL -> setObject(index, value)
                else -> setTime(index, java.sql.Time.valueOf(value))
            }
        is IntArray,
        is LongArray,
        is ShortArray,
        is FloatArray,
        is DoubleArray,
        is BooleanArray,
        is CharArray,
        ->
            throw KapperUnsupportedOperationException(
                "Primitive Kotlin arrays are not supported as SQL array parameters; use List<T> or Array<T> instead",
            )
        is Collection<*> -> {
            val elements = value.toTypedArray()
            val sqlTypeName = inferSqlArrayTypeName(elements, dbFlavour)
            val sqlArray = connection.createArrayOf(sqlTypeName, elements)
            setArray(index, sqlArray)
            return sqlArray::free
        }
        is Array<*> -> {
            val sqlTypeName = inferSqlArrayTypeName(value, dbFlavour)
            val sqlArray = connection.createArrayOf(sqlTypeName, value)
            setArray(index, sqlArray)
            return sqlArray::free
        }
        else -> setObject(index, value)
    }
    return NOOP
}

internal fun inferSqlArrayTypeName(
    elements: Array<*>,
    dbFlavour: DbFlavour,
): String {
    val firstNonNull =
        elements.firstOrNull { it != null }
            ?: throw KapperUnsupportedOperationException(
                "Cannot infer SQL array element type from empty or all-null collection",
            )
    return kotlinToSqlArrayTypeName(firstNonNull::class, dbFlavour)
}

internal fun kotlinToSqlArrayTypeName(
    kClass: KClass<*>,
    dbFlavour: DbFlavour,
): String =
    when (dbFlavour) {
        DbFlavour.POSTGRESQL ->
            when (kClass) {
                Int::class, java.lang.Integer::class -> "int4"
                Long::class, java.lang.Long::class -> "int8"
                Short::class, java.lang.Short::class -> "int2"
                Float::class, java.lang.Float::class -> "float4"
                Double::class, java.lang.Double::class -> "float8"
                Boolean::class, java.lang.Boolean::class -> "bool"
                String::class -> "text"
                BigDecimal::class -> "numeric"
                UUID::class -> "uuid"
                else ->
                    throw KapperUnsupportedOperationException(
                        "Array element type ${kClass.simpleName} is not supported for $dbFlavour",
                    )
            }
        DbFlavour.DUCKDB ->
            when (kClass) {
                Int::class, java.lang.Integer::class -> "INTEGER"
                Long::class, java.lang.Long::class -> "BIGINT"
                Short::class, java.lang.Short::class -> "SMALLINT"
                Float::class, java.lang.Float::class -> "FLOAT"
                Double::class, java.lang.Double::class -> "DOUBLE"
                Boolean::class, java.lang.Boolean::class -> "BOOLEAN"
                String::class -> "VARCHAR"
                BigDecimal::class -> "DECIMAL"
                else ->
                    throw KapperUnsupportedOperationException(
                        "Array element type ${kClass.simpleName} is not supported for $dbFlavour",
                    )
            }
        else ->
            throw KapperUnsupportedOperationException(
                "Array parameters are not supported for $dbFlavour",
            )
    }

fun UUID.toBytes(): ByteArray {
    val buffer = ByteBuffer.wrap(ByteArray(16))
    buffer.putLong(this.mostSignificantBits)
    buffer.putLong(this.leastSignificantBits)
    return buffer.array()
}

val formatters =
    listOf(
        "yyyy-MM-dd",
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss.SSS",
        "yyyy-MM-dd'T'HH:mm",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm:ss.SSS",
        "HH:mm",
        "HH:mm:ss",
        "HH:mm:ss.SSS",
        "HH:mm'Z'",
        "HH:mm:ss'Z'",
        "HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd HH:mm'Z'",
        "yyyy-MM-dd HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
    ).associateWith {
        DateTimeFormatter.ofPattern(it)
    }

fun convertDate(
    resultSet: ResultSet,
    fieldIndex: Int,
    dbFlavour: DbFlavour,
): Date? =
    when (dbFlavour) {
        DbFlavour.SQLITE -> {
            when (val date = resultSet.getObject(fieldIndex)) {
                null -> null
                is Long -> Date(date)
                is String -> convertSQliteDate(date)
                else -> throw KapperUnsupportedOperationException("Conversion from type ${date.javaClass} to Date is not supported")
            }
        }
        else -> resultSet.getDate(fieldIndex)?.let { Date(it.time) }
    }

private fun parseToDate(
    formatter: DateTimeFormatter,
    date: String,
): Date {
    val accessor = formatter.parse(date)
    val instant =
        when {
            accessor.isSupported(java.time.temporal.ChronoField.INSTANT_SECONDS) ->
                Instant.from(accessor)
            accessor.isSupported(java.time.temporal.ChronoField.YEAR) &&
                accessor.isSupported(java.time.temporal.ChronoField.HOUR_OF_DAY) ->
                LocalDateTime.from(accessor).atZone(java.time.ZoneId.systemDefault()).toInstant()
            accessor.isSupported(java.time.temporal.ChronoField.YEAR) ->
                LocalDate.from(accessor).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()
            else ->
                LocalTime.from(accessor).atDate(LocalDate.ofEpochDay(0)).atZone(java.time.ZoneId.systemDefault()).toInstant()
        }
    return Date.from(instant)
}

fun convertSQliteDate(date: String): Date =
    try {
        when {
            date.length > 2 && date[2] == ':' ->
                when (date.length) {
                    5 -> parseToDate(formatters.getValue("HH:mm"), date)
                    6 -> parseToDate(formatters.getValue("HH:mm'Z'"), date)
                    8 -> parseToDate(formatters.getValue("HH:mm:ss"), date)
                    9 -> parseToDate(formatters.getValue("HH:mm:ss'Z'"), date)
                    12 -> parseToDate(formatters.getValue("HH:mm:ss.SSS"), date)
                    13 -> parseToDate(formatters.getValue("HH:mm:ss.SSS'Z'"), date)
                    else -> null
                }

            date.length > 10 && date[10] == 'T' ->
                when (date.length) {
                    16 -> parseToDate(formatters.getValue("yyyy-MM-dd'T'HH:mm"), date)
                    17 -> parseToDate(formatters.getValue("yyyy-MM-dd'T'HH:mm'Z'"), date)
                    19 -> parseToDate(formatters.getValue("yyyy-MM-dd'T'HH:mm:ss"), date)
                    20 -> parseToDate(formatters.getValue("yyyy-MM-dd'T'HH:mm:ss'Z'"), date)
                    23 -> parseToDate(formatters.getValue("yyyy-MM-dd'T'HH:mm:ss.SSS"), date)
                    24 -> parseToDate(formatters.getValue("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"), date)
                    else -> null
                }

            else ->
                when (date.length) {
                    10 -> parseToDate(formatters.getValue("yyyy-MM-dd"), date)
                    16 -> parseToDate(formatters.getValue("yyyy-MM-dd HH:mm"), date)
                    17 -> parseToDate(formatters.getValue("yyyy-MM-dd HH:mm'Z'"), date)
                    19 -> parseToDate(formatters.getValue("yyyy-MM-dd HH:mm:ss"), date)
                    20 -> parseToDate(formatters.getValue("yyyy-MM-dd HH:mm:ss'Z'"), date)
                    23 -> parseToDate(formatters.getValue("yyyy-MM-dd HH:mm:ss.SSS"), date)
                    24 -> parseToDate(formatters.getValue("yyyy-MM-dd HH:mm:ss.SSS'Z'"), date)
                    else -> null
                }
        }
    } catch (_: Exception) {
        null
    } ?: throw KapperUnsupportedOperationException("Cannot convert $date to Date.")
