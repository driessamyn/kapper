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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.testcontainers.containers.PostgreSQLContainer
import java.sql.DriverManager

class KotlinxDateTimeJdbcTest {
    data class Schedule(
        val eventDate: LocalDate,
        val eventTime: LocalTime,
        val eventTimestamp: LocalDateTime,
        val recurrence: DatePeriod,
        val accountingMonth: YearMonth,
        val timeZone: TimeZone,
        val fixedTimeZone: FixedOffsetTimeZone,
        val utcOffset: UtcOffset,
    )

    data class ArraySchedule(val eventTimes: List<LocalTime>, val eventTimestamps: List<LocalDateTime>)

    private val kapper = Kapper.createInstance().apply { converterRegistry.registerKotlinxDateTimeConverters() }

    @Test
    @EnabledIfSystemProperty(named = "db", matches = "(?i:DUCKDB|ALL)?")
    fun `kotlinx datetime values round trip through DuckDB`() {
        val schedule =
            Schedule(
                LocalDate(2025, 11, 9),
                LocalTime(13, 22, 10),
                LocalDateTime(2025, 11, 9, 13, 22, 10),
                DatePeriod(months = 2, days = 3),
                YearMonth(2025, 11),
                TimeZone.of("Europe/London"),
                FixedOffsetTimeZone(UtcOffset.parse("+05:30")),
                UtcOffset.parse("-07:00"),
            )
        DriverManager.getConnection("jdbc:duckdb:").use { connection ->
            kapper.execute(
                connection,
                """
                CREATE TABLE schedules (
                    event_date DATE, event_time TIME, event_timestamp TIMESTAMP, recurrence VARCHAR,
                    accounting_month VARCHAR, time_zone VARCHAR, fixed_time_zone VARCHAR, utc_offset VARCHAR
                )
                """.trimIndent(),
                emptyMap(),
            )
            assertEquals(
                1,
                kapper.execute(
                    connection,
                    """
                    INSERT INTO schedules VALUES (
                        :eventDate, :eventTime, :eventTimestamp, :recurrence,
                        :accountingMonth, :timeZone, :fixedTimeZone, :utcOffset
                    )
                    """.trimIndent(),
                    mapOf(
                        "eventDate" to schedule.eventDate,
                        "eventTime" to schedule.eventTime,
                        "eventTimestamp" to schedule.eventTimestamp,
                        "recurrence" to schedule.recurrence,
                        "accountingMonth" to schedule.accountingMonth,
                        "timeZone" to schedule.timeZone,
                        "fixedTimeZone" to schedule.fixedTimeZone,
                        "utcOffset" to schedule.utcOffset,
                    ),
                ),
            )
            assertEquals(
                schedule,
                kapper.querySingle(Schedule::class.java, connection, "SELECT * FROM schedules", emptyMap()),
            )
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "db", matches = "(?i:POSTGRESQL|ALL)?")
    fun `PostgreSQL temporal columns and arrays map to Kotlin types`() {
        PostgreSQLContainer<Nothing>("postgres:16").use { postgres ->
            postgres.start()
            DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use { connection ->
                kapper.execute(connection, "CREATE TABLE event_times (event_time TIME(6))", emptyMap())
                val eventTime = LocalTime(13, 22, 10, 123456000)
                kapper.execute(connection, "INSERT INTO event_times VALUES (:time)", mapOf("time" to eventTime))
                assertEquals(
                    eventTime,
                    kapper.querySingle(LocalTime::class.java, connection, "SELECT event_time FROM event_times", emptyMap()),
                )
                assertEquals(
                    ArraySchedule(listOf(LocalTime(13, 22, 10)), listOf(LocalDateTime(2025, 11, 9, 13, 22, 10, 123456000))),
                    kapper.querySingle(
                        ArraySchedule::class.java,
                        connection,
                        """
                        SELECT ARRAY[make_time(13, 22, 10)] AS event_times,
                               ARRAY[make_timestamp(2025, 11, 9, 13, 22, 10.123456)] AS event_timestamps
                        """.trimIndent(),
                        emptyMap(),
                    ),
                )
            }
        }
    }
}
