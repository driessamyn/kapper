package net.samyn.kapper.datetime

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinLocalDateTime
import kotlinx.datetime.toKotlinLocalTime
import net.samyn.kapper.Converter
import net.samyn.kapper.ConverterRegistry
import net.samyn.kapper.KapperParseException
import net.samyn.kapper.KapperUnsupportedOperationException
import java.sql.Time
import java.sql.Timestamp
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.time.LocalDate as JavaLocalDate
import java.time.LocalDateTime as JavaLocalDateTime
import java.time.LocalTime as JavaLocalTime

/**
 * Registers kotlinx-datetime converters on this registry. Local dates and times use
 * JDBC temporal bindings. Periods, year-months, zones and offsets use their text forms.
 */
fun ConverterRegistry.registerKotlinxDateTimeConverters() {
    register(
        LocalDate::class,
        converter(LocalDate::toJavaLocalDate) { value ->
            when (value) {
                is JavaLocalDate -> value.toKotlinLocalDate()
                is Date -> Instant.ofEpochMilli(value.time).atZone(ZoneId.systemDefault()).toLocalDate().toKotlinLocalDate()
                else -> LocalDate.parse(value.asText())
            }
        },
    )
    register(
        LocalTime::class,
        converter(LocalTime::toJavaLocalTime) { value ->
            when (value) {
                is JavaLocalTime -> value.toKotlinLocalTime()
                is Time -> value.toLocalTime().toKotlinLocalTime()
                else -> LocalTime.parse(value.asText())
            }
        },
    )
    register(
        LocalDateTime::class,
        converter(LocalDateTime::toJavaLocalDateTime) { value ->
            when (value) {
                is JavaLocalDateTime -> value.toKotlinLocalDateTime()
                is Timestamp -> value.toLocalDateTime().toKotlinLocalDateTime()
                is Instant -> JavaLocalDateTime.ofInstant(value, ZoneId.systemDefault()).toKotlinLocalDateTime()
                else -> LocalDateTime.parse(value.asText())
            }
        },
    )
    register(DatePeriod::class, converter(DatePeriod::toString) { DatePeriod.parse(it.asText()) })
    register(YearMonth::class, converter(YearMonth::toString) { YearMonth.parse(it.asText()) })
    register(TimeZone::class, converter(TimeZone::id) { TimeZone.of(it.asText()) })
    register(
        FixedOffsetTimeZone::class,
        converter(FixedOffsetTimeZone::id) {
            val zone = TimeZone.of(it.asText())
            zone as? FixedOffsetTimeZone ?: throw KapperUnsupportedOperationException("Expected a fixed offset, received ${zone.id}")
        },
    )
    register(UtcOffset::class, converter(UtcOffset::toString) { UtcOffset.parse(it.asText()) })
}

private fun Any.asText(): String =
    when (this) {
        is String -> trimEnd()
        is CharArray -> concatToString().trimEnd()
        else -> throw KapperUnsupportedOperationException("Expected a date or time as text, received ${javaClass.name}")
    }

private fun <T : Any> converter(
    write: (T) -> Any,
    read: (Any) -> T,
): Converter<T> =
    object : Converter<T> {
        override fun read(value: Any): T =
            try {
                read.invoke(value)
            } catch (e: IllegalArgumentException) {
                throw KapperParseException(e.message ?: "Cannot parse kotlinx-datetime value", e)
            }

        override fun write(value: T): Any = write.invoke(value)
    }
