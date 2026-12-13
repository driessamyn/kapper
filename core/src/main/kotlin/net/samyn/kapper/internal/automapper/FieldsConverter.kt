package net.samyn.kapper.internal.automapper

import net.samyn.kapper.DbFlavour
import net.samyn.kapper.Field
import java.sql.JDBCType
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.ZonedDateTime

private val localTimestampText = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}[ T][0-9]{2}:[0-9]{2}(?::[0-9]{2}(?:\\.[0-9]+)?)?")

private val temporalJdbcTypes = setOf(JDBCType.TIME, JDBCType.TIME_WITH_TIMEZONE, JDBCType.TIMESTAMP, JDBCType.TIMESTAMP_WITH_TIMEZONE)

internal val offsetTypes = setOf(OffsetDateTime::class.java, OffsetTime::class.java, ZonedDateTime::class.java)

class FieldsConverter(
    private val converter: SQLTypesConverter = sqlTypesConverter,
) {
    fun convert(
        resultSet: ResultSet,
        fields: Map<String, Field>,
    ) = convert(resultSet, fields) { null }

    internal fun convert(
        resultSet: ResultSet,
        fields: Map<String, Field>,
        typeFor: (String) -> Class<*>?,
    ) = fields.map { (label, field) -> ColumnValue(label, read(resultSet, field, typeFor(label))) }

    internal fun read(
        resultSet: ResultSet,
        field: Field,
        target: Class<*>?,
    ): Any? =
        when {
            field.dbFlavour == DbFlavour.SQLITE && target in offsetTypes &&
                field.type in temporalJdbcTypes ->
                resultSet.getObject(field.columnIndex).let {
                    // For local text and numeric storage, let the driver apply its configured timestamp conversion.
                    if (it is String && !localTimestampText.matches(it)) it else converter.convert(field, resultSet)
                }
            target == OffsetTime::class.java &&
                (field.type == JDBCType.TIME_WITH_TIMEZONE || field.typeName.equals("timetz", true)) ->
                resultSet.getObject(field.columnIndex, OffsetTime::class.java)
            (target == OffsetDateTime::class.java || target == ZonedDateTime::class.java) &&
                (field.type == JDBCType.TIMESTAMP_WITH_TIMEZONE || field.typeName.equals("timestamptz", true)) ->
                resultSet.getObject(field.columnIndex, OffsetDateTime::class.java)
            else -> converter.convert(field, resultSet)
        }
}

data class ColumnValue(val name: String, val value: Any?)
