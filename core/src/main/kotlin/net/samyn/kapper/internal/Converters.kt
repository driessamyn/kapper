@file:JvmSynthetic

package net.samyn.kapper.internal

import net.samyn.kapper.KapperParseException
import net.samyn.kapper.KapperUnsupportedOperationException
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Calendar
import java.util.Date
import java.util.UUID
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlin.uuid.toJavaUuid

internal fun convertInstant(value: Any): Instant =
    when (value) {
        is LocalTime -> {
            value.atDate(LocalDate.now()).toInstant(java.time.ZoneOffset.UTC)
        }

        is LocalDateTime -> {
            value.atZone(java.time.ZoneOffset.systemDefault()).toInstant()
        }

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to Instant",
            )
        }
    }

internal fun convertLocalTime(value: Any): LocalTime =
    when (value) {
        is Instant -> {
            LocalTime.ofInstant(value, java.time.ZoneOffset.systemDefault())
        }

        is String -> {
            LocalTime.parse(value)
        }

        is Long -> {
            LocalTime.ofInstant(Instant.ofEpochMilli(value), java.time.ZoneOffset.systemDefault())
        }

        is Int -> {
            LocalTime.ofInstant(Instant.ofEpochMilli(value.toLong()), java.time.ZoneOffset.systemDefault())
        }

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert value '$value' from ${value.javaClass} to LocalTime",
            )
        }
    }

internal fun convertLocalDateTime(value: Any): LocalDateTime =
    when (value) {
        is Instant -> {
            LocalDateTime.ofInstant(value, java.time.ZoneOffset.systemDefault())
        }

        is String -> {
            LocalDateTime.parse(value)
        }

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to LocalDateTime",
            )
        }
    }

internal fun convertLocalDate(value: Any): LocalDate =
    when (value) {
        is Date -> {
            val cal = Calendar.getInstance()
            cal.time = value
            LocalDate.of(cal[Calendar.YEAR], cal[Calendar.MONTH] + 1, cal[Calendar.DAY_OF_MONTH])
        }
        is LocalDateTime -> {
            value.toLocalDate()
        }
        is String -> {
            LocalDate.parse(value)
        }
        is Instant -> {
            LocalDate.ofInstant(value, java.time.ZoneOffset.systemDefault())
        }
        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to LocalDate",
            )
        }
    }

internal fun convertDate(value: Any): Date =
    when (value) {
        is Instant -> {
            Date.from(value)
        }

        is LocalDateTime -> {
            Date.from(value.atZone(java.time.ZoneOffset.systemDefault()).toInstant())
        }

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to Date",
            )
        }
    }

@OptIn(ExperimentalUuidApi::class)
internal fun convertUUID(value: Any): UUID =
    when (value) {
        is UUID -> value
        is Uuid -> value.toJavaUuid()
        is String -> {
            try {
                UUID.fromString(value)
            } catch (e: Exception) {
                throw KapperParseException(
                    "Cannot parse $value to UUID",
                    e,
                )
            }
        }

        is CharArray -> {
            try {
                UUID.fromString(value.concatToString().trimEnd())
            } catch (e: Exception) {
                throw KapperParseException(
                    "Cannot parse $value to UUID",
                    e,
                )
            }
        }

        is ByteArray -> {
            value.asUUID()
        }

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to UUID",
            )
        }
    }

internal fun convertChar(value: Any): Char =
    when {
        value is Character -> value as Char
        value is String -> {
            if (value.length != 1) {
                throw KapperParseException(
                    "Cannot parse $value to Char (length != 1)",
                )
            }
            value[0]
        }
        value is CharArray -> {
            if (value.size != 1) {
                throw KapperParseException(
                    "Cannot parse $value to Char (size != 1)",
                )
            }
            value[0]
        }
        else -> {
            // Handle primitive char arrays (JVM type '[C')
            // Check by class name to handle primitive char arrays
            val className = value.javaClass.name
            if (className == "[C") {
                // Cast to CharArray - at runtime they are the same
                @Suppress("UNCHECKED_CAST")
                val charArray = value as CharArray
                if (charArray.size != 1) {
                    throw KapperParseException(
                        "Cannot parse $value to Char (size != 1)",
                    )
                }
                charArray[0]
            } else {
                throw KapperUnsupportedOperationException(
                    "Cannot auto-convert from ${value.javaClass} to Char",
                )
            }
        }
    }

internal fun convertInt(value: Any): Int =
    when (value) {
        is Integer -> value.toInt()
        is java.lang.Long -> {
            if (value < Int.MIN_VALUE.toLong() || value > Int.MAX_VALUE.toLong()) {
                throw KapperParseException("Cannot parse $value to Int (out of range)")
            }
            value.toInt()
        }
        is java.lang.Float -> value.toInt()
        is Float -> value.toInt()
        is BigDecimal -> value.toInt()

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to Int",
            )
        }
    }

internal fun convertLong(value: Any): Long =
    when (value) {
        is java.lang.Long -> value.toLong()
        is Long -> value
        is Int -> value.toLong()
        is java.lang.Integer -> value.toLong()
        is Float -> value.toLong()
        is java.lang.Float -> value.toLong()
        is Double -> value.toLong()
        is java.lang.Double -> value.toLong()
        is BigDecimal -> value.toLong()
        is Short -> value.toLong()
        is java.lang.Short -> value.toLong()
        is Byte -> value.toLong()
        is java.lang.Byte -> value.toLong()

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to Long",
            )
        }
    }

internal fun convertFloat(value: Any): Float =
    when (value) {
        is java.lang.Float -> value.toFloat()
        is Float -> value
        is java.lang.Double -> value.toFloat()
        is Double -> value.toFloat()
        is BigDecimal -> value.toFloat()

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to Float",
            )
        }
    }

internal fun convertDouble(value: Any): Double =
    when (value) {
        is java.lang.Double -> value.toDouble()
        is Double -> value
        is java.lang.Float -> value.toDouble()
        is Float -> value.toDouble()
        is BigDecimal -> value.toDouble()

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to Double",
            )
        }
    }

internal fun convertBigDecimal(value: Any): BigDecimal =
    when (value) {
        is BigDecimal -> value
        is Double -> BigDecimal.valueOf(value)
        is Float -> BigDecimal.valueOf(value.toDouble())
        is Long -> BigDecimal.valueOf(value)
        is Int -> BigDecimal.valueOf(value.toLong())
        is String -> BigDecimal(value)

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to BigDecimal",
            )
        }
    }

internal fun convertBoolean(value: Any): Boolean =
    when (value) {
        is java.lang.Boolean -> value as Boolean
        is String -> {
            value == "1" || value.toBoolean()
        }

        is Int -> {
            value != 0
        }

        is java.lang.Integer -> {
            value != 0
        }

        is Byte -> {
            value != 0.toByte()
        }

        is java.lang.Byte -> {
            value != 0.toByte()
        }

        is Short -> {
            value != 0.toShort()
        }

        is java.lang.Short -> {
            value != 0.toShort()
        }

        is Long -> {
            value != 0L
        }

        is java.lang.Long -> {
            value != 0L
        }

        is Float -> {
            value != 0.0f
        }

        is java.lang.Float -> {
            value != 0.0f
        }

        is Double -> {
            value != 0.0
        }

        is java.lang.Double -> {
            value != 0.0
        }

        is BigDecimal -> {
            value.signum() != 0
        }

        else -> {
            throw KapperUnsupportedOperationException(
                "Cannot auto-convert from ${value.javaClass} to Boolean",
            )
        }
    }

internal fun convertString(value: Any): String = if (value is CharArray) value.concatToString() else value.toString()

fun ByteArray.asUUID(): UUID {
    val b = ByteBuffer.wrap(this)
    return UUID(b.getLong(), b.getLong())
}
