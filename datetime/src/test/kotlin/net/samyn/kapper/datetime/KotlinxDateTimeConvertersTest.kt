package net.samyn.kapper.datetime

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.YearMonth
import net.samyn.kapper.Kapper
import net.samyn.kapper.KapperParseException
import net.samyn.kapper.KapperUnsupportedOperationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.sql.Time
import java.sql.Timestamp
import java.time.ZoneId
import java.util.Date
import java.time.LocalDate as JavaLocalDate
import java.time.LocalDateTime as JavaLocalDateTime
import java.time.LocalTime as JavaLocalTime

class KotlinxDateTimeConvertersTest {
    private val kapper = Kapper.createInstance().apply { converterRegistry.registerKotlinxDateTimeConverters() }

    @Test
    fun `local dates and times accept JDBC objects and ISO text`() {
        val registry = kapper.converterRegistry
        val date = LocalDate(2025, 11, 9)
        val time = LocalTime(13, 22, 10)
        val timestamp = LocalDateTime(2025, 11, 9, 13, 22, 10)
        val dateConverter = requireNotNull(registry.get(LocalDate::class))
        val timeConverter = requireNotNull(registry.get(LocalTime::class))
        val timestampConverter = requireNotNull(registry.get(LocalDateTime::class))

        val javaDate = JavaLocalDate.of(2025, 11, 9)
        val javaTime = JavaLocalTime.of(13, 22, 10)
        val javaTimestamp = JavaLocalDateTime.of(2025, 11, 9, 13, 22, 10)
        val instant = javaTimestamp.atZone(ZoneId.systemDefault()).toInstant()

        assertEquals(javaDate, dateConverter.write(date))
        assertEquals(javaTime, timeConverter.write(time))
        assertEquals(javaTimestamp, timestampConverter.write(timestamp))
        assertEquals(date, dateConverter.read(javaDate))
        assertEquals(date, dateConverter.read(Date.from(instant)))
        assertEquals(date, dateConverter.read("2025-11-09   ".toCharArray()))
        assertEquals(time, timeConverter.read("13:22:10   "))
        assertEquals(time, timeConverter.read(javaTime))
        assertEquals(time, timeConverter.read(Time.valueOf(javaTime)))
        assertEquals(timestamp, timestampConverter.read(javaTimestamp))
        assertEquals(timestamp, timestampConverter.read(Timestamp.valueOf(javaTimestamp)))
        assertEquals(timestamp, timestampConverter.read(instant))
        assertEquals(timestamp, timestampConverter.read("2025-11-09T13:22:10"))
        assertThrows<KapperUnsupportedOperationException> { dateConverter.read(42) }
        assertThrows<KapperParseException> { dateConverter.read("November") }
    }

    @Test
    fun `calendar amounts and zones round trip as text`() {
        fun <T : Any> roundTrip(
            type: kotlin.reflect.KClass<T>,
            value: T,
        ) {
            val converter = requireNotNull(kapper.converterRegistry.get(type))
            assertEquals(value, converter.read(converter.write(value)))
        }

        roundTrip(DatePeriod::class, DatePeriod(months = 2, days = 3))
        roundTrip(YearMonth::class, YearMonth(2025, 11))
        roundTrip(TimeZone::class, TimeZone.of("Europe/London"))
        roundTrip(FixedOffsetTimeZone::class, FixedOffsetTimeZone(UtcOffset.parse("+05:30")))
        roundTrip(UtcOffset::class, UtcOffset.parse("-07:00"))
    }

    @Test
    fun `fixed time zone rejects a region time zone`() {
        val converter = requireNotNull(kapper.converterRegistry.get(FixedOffsetTimeZone::class))

        assertThrows<KapperUnsupportedOperationException> { converter.read("Europe/London") }
    }
}
