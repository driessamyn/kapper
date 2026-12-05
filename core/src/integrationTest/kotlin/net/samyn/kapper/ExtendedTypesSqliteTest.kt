@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package net.samyn.kapper

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.math.BigInteger
import java.sql.DriverManager
import java.time.Duration
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.Period
import java.time.Year
import java.time.YearMonth
import java.time.ZonedDateTime
import java.util.Optional
import kotlin.time.Instant
import kotlin.uuid.Uuid

class ExtendedTypesSqliteTest {
    enum class Status { ACTIVE, ARCHIVED }

    @JvmInline
    value class CustomerId(val value: Int)

    data class Customer(
        val id: CustomerId,
        val legacyId: Uuid,
        val status: Status,
        val nickname: Optional<String>,
        val outstanding: BigInteger,
        val localMeeting: OffsetDateTime,
        val openingTime: OffsetTime,
        val zonedMeeting: ZonedDateTime,
        val notice: Duration,
        val renewal: Period,
        val taxYear: Year,
        val statementMonth: YearMonth,
        val recordedAt: Instant,
    )

    @Test
    fun `typed values bind and read against SQLite`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.execute(
                """
                CREATE TABLE customers (
                    id INTEGER,
                    legacy_id TEXT,
                    status TEXT,
                    nickname TEXT,
                    outstanding TEXT,
                    local_meeting TEXT,
                    opening_time TEXT,
                    zoned_meeting TEXT,
                    notice TEXT,
                    renewal TEXT,
                    tax_year TEXT,
                    statement_month TEXT,
                    recorded_at TEXT
                )
                """.trimIndent(),
            )
            val customer =
                Customer(
                    CustomerId(42),
                    Uuid.parse("3d624eba-d5a2-4d97-bfe4-c35cdd148270"),
                    Status.ARCHIVED,
                    Optional.of("Kit"),
                    BigInteger("123456789012345678901234567890"),
                    OffsetDateTime.parse("2025-06-03T09:00:00+02:00"),
                    OffsetTime.parse("09:00:01+05:30"),
                    ZonedDateTime.parse("2025-06-03T09:00:00+01:00[Europe/London]"),
                    Duration.parse("PT36H"),
                    Period.parse("P3M"),
                    Year.of(2025),
                    YearMonth.of(2025, 6),
                    Instant.parse("2025-06-03T09:00:00.123456789Z"),
                )
            connection.execute(
                """
                INSERT INTO customers VALUES (
                    :id, :legacyId, :status, :nickname, :outstanding, :localMeeting, :openingTime,
                    :zonedMeeting, :notice, :renewal, :taxYear, :statementMonth, :recordedAt
                )
                """.trimIndent(),
                "id" to customer.id,
                "legacyId" to customer.legacyId,
                "status" to customer.status,
                "nickname" to customer.nickname,
                "outstanding" to customer.outstanding,
                "localMeeting" to customer.localMeeting,
                "openingTime" to customer.openingTime,
                "zonedMeeting" to customer.zonedMeeting,
                "notice" to customer.notice,
                "renewal" to customer.renewal,
                "taxYear" to customer.taxYear,
                "statementMonth" to customer.statementMonth,
                "recordedAt" to customer.recordedAt,
            )
            connection.querySingle<Customer>("SELECT * FROM customers") shouldBe customer
            connection.querySingleValue<Int>("SELECT id FROM customers") shouldBe 42
            connection.querySingleValue<String>("SELECT status FROM customers") shouldBe "ARCHIVED"
            connection.query<Map<String, Any?>>("SELECT id AS customer_id, nickname FROM customers") shouldBe
                listOf(mapOf("customer_id" to 42, "nickname" to "Kit"))
        }
    }
}
