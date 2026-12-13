@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package net.samyn.kapper

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.beInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.samyn.kapper.internal.RegisteredAutoConverter
import net.samyn.kapper.internal.automapper.TagRecord
import net.samyn.kapper.internal.automapper.VectorRecord
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import java.math.BigDecimal
import java.math.BigInteger
import java.sql.Connection
import java.sql.DatabaseMetaData
import java.sql.JDBCType
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.ResultSetMetaData
import java.sql.SQLFeatureNotSupportedException
import java.sql.Timestamp
import java.time.Duration
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.Period
import java.time.Year
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException
import java.util.Optional
import java.util.UUID
import kotlin.uuid.toKotlinUuid

@Isolated
class TypeMappingTest {
    enum class State {
        ACTIVE,
        CLOSED,
        ;

        override fun toString(): String = name.lowercase()
    }

    enum class CaseSensitiveName { ACTIVE, Active }

    data class Order(val state: State)

    data class Tags(val labels: List<String?>)

    data class NonNullTags(val labels: List<String>)

    data class NullableList(val labels: List<String>?)

    data class AnyList(val labels: List<*>)

    data class BoundedList<T : Any>(val labels: List<T>)

    data class OptionalList(val labels: Optional<List<String>>)

    data class NestedList(val labels: List<List<String>>)

    data class NullableNestedList(val labels: List<List<String>?>)

    data class UnknownOptional(val labels: Optional<*>)

    @JvmInline
    value class RecursiveList(val values: List<RecursiveList>)

    data class RecursiveListRow(val labels: RecursiveList?)

    @JvmInline
    value class WrappedStrings(val value: List<String>)

    data class WrappedList(val labels: WrappedStrings?)

    class FixedStringList(values: Collection<String> = emptyList()) : ArrayList<String>(values)

    data class ConcreteList(val id: Int, val labels: FixedStringList = FixedStringList())

    @JvmInline
    value class WrappedDuration(val duration: Duration)

    data class Code(val value: String)

    data class CodedRow(val code: Code)

    @JvmInline
    value class WrappedCode(val code: Code)

    @JvmInline
    value class Codes(val values: List<Code>)

    data class VectorRow(val embedding: FloatArray)

    data class VectorListRow(val embedding: List<Float>)

    data class Defaults(val id: Int, val name: String = "default")

    @JvmInline
    value class AccountId(private val value: Int)

    data class Account(val id: AccountId, val nickname: Optional<String>)

    data class TimeRow(val moment: ZonedDateTime, val offset: Optional<OffsetTime>)

    data class Column(val name: String, val type: JDBCType = JDBCType.VARCHAR, val typeName: String = type.name)

    private class Jdbc(vararg columns: Column, row: Boolean = true, productName: String = "PostgreSQL") {
        val result = mockk<ResultSet>(relaxed = true)
        val statement = mockk<PreparedStatement>(relaxed = true)
        val connection = mockk<Connection>()

        init {
            val metadata = mockk<ResultSetMetaData>()
            every { metadata.columnCount } returns columns.size
            columns.forEachIndexed { index, column ->
                every { metadata.getColumnLabel(index + 1) } returns column.name
                every { metadata.getColumnType(index + 1) } returns column.type.vendorTypeNumber
                every { metadata.getColumnTypeName(index + 1) } returns column.typeName
            }
            every { result.metaData } returns metadata
            every { result.next() } returns row andThen false
            every { connection.metaData } returns
                mockk<DatabaseMetaData> {
                    every { databaseProductName } returns productName
                }
            every { connection.prepareStatement(any()) } returns statement
            every { statement.executeQuery() } answers {
                every { result.next() } returns row andThen false
                result
            }
        }
    }

    @Test
    fun `scalars use the single column and validate the result shape even without rows`() {
        val ints = Jdbc(Column("number", JDBCType.INTEGER))
        every { ints.result.getInt(1) } returns 42
        ints.connection.query<Int>("SELECT 42") shouldBe listOf(42)
        ints.connection.querySingleValue<Int>("SELECT 42") shouldBe 42

        val strings = Jdbc(Column("name"))
        every { strings.result.getString(1) } returns "Kapper"
        strings.connection.query<String>("SELECT name FROM users") shouldBe listOf("Kapper")
        strings.connection.queryScalar<String>("SELECT name FROM users") shouldBe listOf("Kapper")

        val id = UUID.randomUUID()
        every { strings.result.getString(1) } returns id.toString()
        strings.connection.query<UUID>("SELECT id FROM users") shouldBe listOf(id)

        val duplicates = Jdbc(Column("name"), Column("name"), row = false)
        shouldThrow<KapperMappingException> {
            duplicates.connection.querySingle<String>("SELECT a AS name, b AS name FROM users WHERE 1 = 0")
        }.message shouldContain "exactly one column"

        val nullValue = Jdbc(Column("name", JDBCType.NULL))
        shouldThrow<KapperMappingException> { nullValue.connection.queryScalar<String>("SELECT NULL AS name") }
            .message shouldContain "SQL NULL"
        nullValue.connection.querySingle<Optional<String>>("SELECT NULL AS name") shouldBe Optional.empty<String>()
    }

    @Test
    fun `maps preserve driver labels, values and nulls`() {
        val jdbc = Jdbc(Column("Name"), Column("order_COUNT", JDBCType.INTEGER), Column("Missing", JDBCType.NULL))
        every { jdbc.result.getObject(1) } returns "Kapper"
        every { jdbc.result.getObject(2) } returns 12
        every { jdbc.result.getObject(3) } returns null
        jdbc.connection.query<Map<String, Any?>>("SELECT name, count, null FROM users") shouldBe
            listOf(linkedMapOf("Name" to "Kapper", "order_COUNT" to 12, "Missing" to null))
    }

    @Test
    fun `enums read by case insensitive name and write by declared name`() {
        val jdbc = Jdbc(Column("order_state", JDBCType.CHAR))
        every { jdbc.result.getString(1) } returns "aCtIvE  "
        jdbc.connection.querySingle<State>("SELECT order_state FROM orders") shouldBe State.ACTIVE
        every { jdbc.result.getString(1) } returns "Active"
        jdbc.connection.querySingle<CaseSensitiveName>("SELECT order_state FROM orders") shouldBe CaseSensitiveName.Active

        every { jdbc.result.getString(1) } returns "active"
        shouldThrow<KapperMappingException> {
            jdbc.connection.querySingle<CaseSensitiveName>("SELECT order_state FROM orders")
        }.message shouldContain "ambiguous"

        val orders = Jdbc(Column("state"))
        every { orders.result.getString(1) } returns "cLoSeD"
        orders.connection.query<Order>("SELECT state FROM orders") shouldBe listOf(Order(State.CLOSED))
        orders.connection.execute("UPDATE orders SET state = :state", "state" to State.CLOSED)
        verify { orders.statement.setString(1, "CLOSED") }

        every { orders.result.getString(1) } returns "pending"
        val message =
            shouldThrow<KapperMappingException> {
                orders.connection.query<Order>("SELECT state FROM orders")
            }.message
        message shouldContain "column 'state'"
        message shouldContain "pending"
        message shouldContain "ACTIVE, CLOSED"
    }

    @Test
    fun `registered converters read and write on their own instance and can be removed`() {
        val kapper = Kapper.createInstance()
        val registry = kapper.converterRegistry
        val codec =
            object : Converter<Code> {
                override fun read(value: Any): Code = Code(value.toString().removePrefix("code:"))

                override fun write(value: Code): Any = "code:${value.value}"
            }
        registry.register(Code::class, codec)
        registry.get(Code::class.java) shouldBe codec
        val fixed = Jdbc(Column("code", JDBCType.CHAR))
        every { fixed.result.getString(1) } returns "code:ABC   "
        kapper.querySingle(CodedRow::class.java, fixed.connection, "SELECT code", emptyMap()) shouldBe CodedRow(Code("ABC"))
        val jdbc = Jdbc(Column("code"))
        every { jdbc.result.getString(1) } returns "code:ABC"
        kapper.querySingle(CodedRow::class.java, jdbc.connection, "SELECT code", emptyMap())?.code?.value shouldBe "ABC"
        kapper.query(Code::class.java, jdbc.connection, "SELECT code", emptyMap()).single().value shouldBe "ABC"
        kapper.execute(jdbc.connection, "INSERT INTO codes VALUES (:code)", mapOf("code" to Code("ABC")))
        verify { jdbc.statement.setString(1, "code:ABC") }

        shouldThrow<KapperUnsupportedOperationException> { jdbc.connection.query<CodedRow>("SELECT code") }
        registry.unregister(Code::class) shouldBe true
        registry.unregister(Code::class.java) shouldBe false
        registry.get(Code::class) shouldBe null
        shouldThrow<KapperUnsupportedOperationException> {
            kapper.querySingle(CodedRow::class.java, jdbc.connection, "SELECT code", emptyMap())
        }

        registry.register(Code::class, codec)
        registry.clear()
        registry.get(Code::class) shouldBe null

        val global = Kapper.converterRegistry
        try {
            global.register(Code::class, codec)
            jdbc.connection.querySingle<Code>("SELECT code")?.value shouldBe "ABC"
        } finally {
            global.unregister(Code::class)
        }
        global.get(Code::class) shouldBe null
        val plain = Jdbc(Column("value"))
        every { plain.result.getString(1) } returns "code:ABC"
        plain.connection.querySingle<Code>("SELECT value") shouldBe Code("code:ABC")
        jdbc.connection.querySingle<String>("SELECT code") shouldBe "code:ABC"
    }

    @Test
    fun `registered readers apply to array elements already of the target type`() {
        val kapper = Kapper.createInstance()
        kapper.converterRegistry.register(
            String::class,
            object : Converter<String> {
                override fun read(value: Any): String = (value as String).removePrefix("tag:")

                override fun write(value: String): Any = value
            },
        )
        val jdbc = Jdbc(Column("labels", JDBCType.ARRAY))
        val array = mockk<java.sql.Array>(relaxed = true)
        every { array.array } returns arrayOf("tag:one", null, "tag:two")
        every { jdbc.result.getArray(1) } returns array
        kapper.querySingle(Tags::class.java, jdbc.connection, "SELECT labels", emptyMap()) shouldBe Tags(listOf("one", null, "two"))
        shouldThrow<KapperMappingException> {
            kapper.querySingle(NonNullTags::class.java, jdbc.connection, "SELECT labels", emptyMap())
        }.message shouldContain "non-null list element"
    }

    @Test
    fun `Java record lists use declared element converters inside and outside optionals`() {
        val kapper = Kapper.createInstance()
        kapper.converterRegistry.register(
            String::class,
            object : Converter<String> {
                override fun read(value: Any): String = (value as String).removePrefix("tag:")

                override fun write(value: String): Any = value
            },
            jdbcTypeName = "tag_text",
        )
        val jdbc = Jdbc(Column("labels", JDBCType.ARRAY), Column("alternate_labels", JDBCType.ARRAY))
        val array = mockk<java.sql.Array>(relaxed = true)
        every { array.array } returns arrayOf("tag:one")
        every { array.baseTypeName } returns "TAG_TEXT"
        every { jdbc.result.getArray(any<Int>()) } returns array
        kapper.querySingle(TagRecord::class.java, jdbc.connection, "SELECT labels, alternate_labels", emptyMap()) shouldBe
            TagRecord(listOf("one"), Optional.of(listOf("one")))

        every { array.baseTypeName } throws SQLFeatureNotSupportedException()
        kapper.querySingle(TagRecord::class.java, jdbc.connection, "SELECT labels, alternate_labels", emptyMap()) shouldBe
            TagRecord(listOf("tag:one"), Optional.of(listOf("tag:one")))
    }

    @Test
    fun `value classes preserve generic list elements and their JDBC types`() {
        val kapper = Kapper.createInstance()
        kapper.converterRegistry.register(
            Code::class,
            object : Converter<Code> {
                override fun read(value: Any): Code = Code((value as String).removePrefix("tag:"))

                override fun write(value: Code): Any = value.value
            },
            jdbcTypeName = "tag_text",
        )
        val jdbc = Jdbc(Column("codes", JDBCType.ARRAY, "_tag_text"))
        val array = mockk<java.sql.Array>(relaxed = true)
        every { array.array } returns arrayOf("tag:one")
        every { array.baseTypeName } returns "tag_text"
        every { jdbc.result.getArray(1) } returns array
        kapper.querySingle(Codes::class.java, jdbc.connection, "SELECT codes", emptyMap()) shouldBe Codes(listOf(Code("one")))
    }

    @Test
    fun `record lists materialise the declared concrete type`() {
        val jdbc = Jdbc(Column("labels", JDBCType.ARRAY))
        val array = mockk<java.sql.Array>(relaxed = true)
        every { array.array } returns arrayOf("one", "two")
        every { jdbc.result.getArray(1) } returns array

        val row = jdbc.connection.querySingle<TagRecord.LinkedTags>("SELECT labels")
        row?.labels() shouldBe java.util.LinkedList(listOf("one", "two"))
        val failure =
            shouldThrow<KapperMappingException> {
                jdbc.connection.querySingle<TagRecord.CustomTags>("SELECT labels")
            }
        failure.message shouldContain "register a converter"
        failure.cause should beInstanceOf<NoSuchMethodException>()
    }

    @Test
    fun `unbounded record optionals reject unhandled vendor values`() {
        val kapper = Kapper.createInstance()
        kapper.converterRegistry.register(
            Code::class,
            object : Converter<Code> {
                override fun read(value: Any): Code = Code(value.toString())

                override fun write(value: Code): Any = value.value
            },
            jdbcTypeName = "custom_code",
        )
        val jdbc = Jdbc(Column("payload", JDBCType.OTHER, "custom_code"))
        every { jdbc.result.getObject(1) } returns 123
        shouldThrow<KapperUnsupportedOperationException> {
            kapper.querySingle(TagRecord.WildcardPayload::class.java, jdbc.connection, "SELECT payload", emptyMap())
        }.message shouldContain "custom_code"
    }

    @Test
    fun `registered converter parse failures identify the column`() {
        val kapper = Kapper.createInstance()
        val parseFailure = KapperParseException("Malformed code")
        kapper.converterRegistry.register(
            Code::class,
            object : Converter<Code> {
                override fun read(value: Any): Code = throw parseFailure

                override fun write(value: Code): Any = value.value
            },
        )
        val jdbc = Jdbc(Column("code"))
        every { jdbc.result.getString(1) } returns "invalid"
        val failure =
            shouldThrow<KapperParseException> {
                kapper.querySingle(CodedRow::class.java, jdbc.connection, "SELECT code", emptyMap())
            }
        failure.message shouldContain "column 'code'"
        failure.cause shouldBe parseFailure
    }

    @Test
    fun `reified scalar queries preserve the optional element type`() {
        val jdbc = Jdbc(Column("state", JDBCType.CHAR))
        every { jdbc.result.getString(1) } returns "active   "
        val active = Optional.of(State.ACTIVE)

        jdbc.connection.query<Optional<State>>("SELECT state") shouldBe listOf(active)
        jdbc.connection.querySingle<Optional<State>>("SELECT state") shouldBe active
        jdbc.connection.queryScalar<Optional<State>>("SELECT state") shouldBe listOf(active)
        jdbc.connection.querySingleValue<Optional<State>>("SELECT state") shouldBe active
        jdbc.connection.executeReturning<Optional<State>>("UPDATE items SET state = 'ACTIVE' RETURNING state") shouldBe listOf(active)
        jdbc.connection.executeReturning<Optional<State>, String>(
            "UPDATE items SET state = :state RETURNING state", "ACTIVE", "state" to { it },
        ) shouldBe listOf(active)
    }

    @Test
    fun `extended types parse fixed width text columns`() {
        val jdbc = Jdbc(Column("duration", JDBCType.CHAR))
        every { jdbc.result.getString(1) } returns "PT1H   "
        jdbc.connection.querySingle<Duration>("SELECT duration") shouldBe Duration.ofHours(1)
        jdbc.connection.querySingle<String>("SELECT duration") shouldBe "PT1H   "
    }

    @Test
    fun `padded fixed width text maps to parsed national characters and Kotlin UUIDs`() {
        val national = Jdbc(Column("text_value", JDBCType.NCHAR))
        every { national.result.getString(1) } returns "PT1H   "
        national.connection.querySingle<Duration>("SELECT text_value") shouldBe Duration.ofHours(1)
        every { national.result.getString(1) } returns "ACTIVE   "
        national.connection.querySingle<State>("SELECT text_value") shouldBe State.ACTIVE

        val fixed = Jdbc(Column("uuid_value", JDBCType.CHAR))
        val uuid = UUID.randomUUID().toKotlinUuid()
        every { fixed.result.getString(1) } returns "$uuid   "
        fixed.connection.querySingle<kotlin.uuid.Uuid>("SELECT uuid_value") shouldBe uuid
        every { national.result.getString(1) } returns "$uuid   "
        national.connection.querySingle<kotlin.uuid.Uuid>("SELECT text_value") shouldBe uuid
    }

    @Test
    fun `JSON and vectors use built in JDBC OTHER conversions`() {
        val json = Jdbc(Column("payload", JDBCType.OTHER, "jsonb"))
        every { json.result.getString(1) } returns """{"count":3}"""
        json.connection.querySingle<String>("SELECT payload") shouldBe """{"count":3}"""

        val vector = Jdbc(Column("embedding", JDBCType.OTHER, "vector"))
        every { vector.result.getString(1) } returns "[1,-2.25, 3e-1]"
        vector.connection.querySingle<VectorRow>("SELECT embedding")?.embedding?.toList() shouldBe listOf(1f, -2.25f, 0.3f)
        vector.connection.querySingle<VectorListRow>("SELECT embedding")?.embedding shouldBe listOf(1f, -2.25f, 0.3f)
        vector.connection.querySingle<List<Float>>("SELECT embedding") shouldBe listOf(1f, -2.25f, 0.3f)
        every { vector.result.getString(1) } returns "[]"
        vector.connection.querySingle<FloatArray>("SELECT embedding")?.size shouldBe 0
        every { vector.result.getString(1) } returns "[invalid]"
        shouldThrow<KapperMappingException> { vector.connection.querySingle<FloatArray>("SELECT embedding") }
            .message shouldContain "invalid"
        every { vector.result.getString(1) } returns "invalid"
        shouldThrow<KapperMappingException> { vector.connection.querySingle<FloatArray>("SELECT embedding") }
            .message shouldContain "bracketed"
    }

    @Test
    fun `registered vendor type reads use the original driver value`() {
        val jdbc = Jdbc(Column("code", JDBCType.OTHER, "custom_code"))
        every { jdbc.result.getObject(1) } returns 123
        shouldThrow<KapperUnsupportedOperationException> { jdbc.connection.query<CodedRow>("SELECT code") }
            .message shouldContain "ConverterRegistry"

        val registry = ConverterRegistry()
        val kapper = Kapper.createInstance(strict = false, converterRegistry = registry)
        registry.register(
            Code::class.java,
            object : Converter<Code> {
                override fun read(value: Any): Code = Code((value as Int).toString())

                override fun write(value: Code): Any = value.value.toInt()
            },
            jdbcTypeName = "CUSTOM_CODE",
        )
        kapper.query(CodedRow::class.java, jdbc.connection, "SELECT code", emptyMap()).single().code.value shouldBe "123"
        kapper.querySingle(WrappedCode::class.java, jdbc.connection, "SELECT code", emptyMap()) shouldBe WrappedCode(Code("123"))
        shouldThrow<KapperUnsupportedOperationException> {
            kapper.query(String::class.java, jdbc.connection, "SELECT code", emptyMap())
        }.message shouldContain "custom_code"
    }

    @Test
    fun `strict mode validates missing tokens unmatched columns and constructor defaults`() {
        val strict = Kapper.createInstance(strict = true)
        val jdbc = Jdbc(Column("id", JDBCType.INTEGER))
        shouldThrow<KapperParseException> {
            strict.execute(jdbc.connection, "INSERT INTO users VALUES (:name, :id)", mapOf("id" to 5))
        }.message shouldContain "'name'"
        shouldThrow<KapperParseException> {
            strict.query(Int::class.java, jdbc.connection, "SELECT @value", emptyMap())
        }.message shouldContain "'value'"
        Kapper.createInstance().execute(jdbc.connection, "INSERT INTO users VALUES (:name)", emptyMap())
        every { jdbc.result.getInt(1) } returns 5
        jdbc.connection.querySingle<Defaults>("SELECT id FROM users") shouldBe Defaults(5)
        shouldThrow<KapperMappingException> {
            strict.query(Defaults::class.java, jdbc.connection, "SELECT id FROM users", emptyMap())
        }.message shouldContain "defaulted constructor parameters: name"

        val extra = Jdbc(Column("id", JDBCType.INTEGER), Column("name"), Column("extra"))
        every { extra.result.getString(2) } returns "Kapper"
        extra.connection.querySingle<Defaults>("SELECT id, name, extra FROM users") shouldBe Defaults(0, "Kapper")
        shouldThrow<KapperMappingException> {
            strict.querySingle(Defaults::class.java, extra.connection, "SELECT id, name, extra FROM users", emptyMap())
        }.message shouldContain "Unmatched result columns: extra"
    }

    @Test
    fun `strict mode rejects exact and normalised duplicate aliases before reading rows`() {
        val strict = Kapper.createInstance(strict = true)
        for (alias in listOf("id", "I_D")) {
            val jdbc = Jdbc(Column("id", JDBCType.INTEGER), Column(alias, JDBCType.INTEGER), row = false)
            shouldThrow<KapperMappingException> {
                strict.query(Defaults::class.java, jdbc.connection, "SELECT a AS id, b AS $alias FROM users", emptyMap())
            }.message shouldContain "Duplicate result column labels"
            verify(exactly = 0) { jdbc.result.next() }
        }
    }

    @Test
    fun `strict records map optional vector and time components and reject extra columns`() {
        val embedding = Column("embedding", JDBCType.OTHER, "vector")
        val offset = Column("offset", JDBCType.TIME, "timetz")
        val strict = Kapper.createInstance(strict = true)
        val jdbc = Jdbc(embedding, offset)
        val time = OffsetTime.parse("12:34:56+02:00")
        every { jdbc.result.getString(1) } returns "[1,2]" andThen null
        every { jdbc.result.getObject(2, OffsetTime::class.java) } returns time andThen null
        strict.querySingle(VectorRecord::class.java, jdbc.connection, "SELECT embedding, offset FROM documents", emptyMap()) shouldBe
            VectorRecord(Optional.of(listOf(1f, 2f)), Optional.of(time))
        strict.querySingle(VectorRecord::class.java, jdbc.connection, "SELECT embedding, offset FROM documents", emptyMap()) shouldBe
            VectorRecord(Optional.empty(), Optional.empty())

        val extra = Jdbc(embedding, offset, Column("extra"))
        shouldThrow<KapperMappingException> {
            strict.query(VectorRecord::class.java, extra.connection, "SELECT embedding, offset, extra FROM documents", emptyMap())
        }.message shouldContain "Unmatched result columns: extra"
    }

    @Test
    fun `invalid extended values report the column and preserve the cause`() {
        val text = Jdbc(Column("input"))
        every { text.result.getString(1) } returns "invalid"
        val invalidTypes =
            mapOf(
                Duration::class.java to DateTimeParseException::class.java,
                kotlin.time.Instant::class.java to IllegalArgumentException::class.java,
                BigInteger::class.java to NumberFormatException::class.java,
            )
        for ((target, expectedCause) in invalidTypes) {
            val failure =
                shouldThrow<KapperParseException> {
                    Kapper.instance.querySingle(target, text.connection, "SELECT input", emptyMap())
                }
            failure.message shouldContain "column 'input'"
            expectedCause.isInstance(failure.cause?.cause) shouldBe true
        }
        val decimal = Jdbc(Column("input", JDBCType.NUMERIC))
        every { decimal.result.getBigDecimal(1) } returns BigDecimal("1.5")
        val failure =
            shouldThrow<KapperParseException> {
                decimal.connection.querySingle<BigInteger>("SELECT input")
            }
        failure.message shouldContain "column 'input'"
        failure.cause?.cause should beInstanceOf<ArithmeticException>()
    }

    @Test
    fun `additional temporal types round trip through their JDBC representations`() {
        fun <T : Any> roundTripAsText(
            type: Class<T>,
            value: T,
        ) {
            var bound: String? = null
            val jdbc = Jdbc(Column("value"))
            every { jdbc.statement.setString(1, any()) } answers { bound = secondArg() }
            every { jdbc.result.getString(1) } answers { bound }
            jdbc.connection.execute("INSERT INTO dates VALUES (:value)", "value" to value)
            Kapper.instance.querySingle(type, jdbc.connection, "SELECT value FROM dates", emptyMap()) shouldBe value
        }

        roundTripAsText(ZonedDateTime::class.java, ZonedDateTime.parse("2025-06-03T09:00+01:00[Europe/London]"))
        roundTripAsText(Duration::class.java, Duration.parse("PT2H10.123S"))
        roundTripAsText(Period::class.java, Period.parse("P3Y6M4D"))
        roundTripAsText(Year::class.java, Year.of(2025))
        roundTripAsText(YearMonth::class.java, YearMonth.of(2025, 6))
        roundTripAsText(kotlin.time.Instant::class.java, kotlin.time.Instant.parse("2025-06-03T09:00:00.123456789Z"))

        val time = OffsetTime.parse("09:00:01+05:30")
        val moment = OffsetDateTime.parse("2025-06-03T09:00:00+02:00")
        val jdbc = Jdbc(Column("moment", JDBCType.TIMESTAMP, "timestamptz"), Column("offset", JDBCType.TIME_WITH_TIMEZONE))
        every { jdbc.result.getObject(1, OffsetDateTime::class.java) } returns moment
        every { jdbc.result.getObject(2, OffsetTime::class.java) } returns time
        jdbc.connection.execute("INSERT INTO dates VALUES (:moment, :offset)", "moment" to moment, "offset" to time)
        verify {
            jdbc.statement.setObject(1, moment)
            jdbc.statement.setObject(2, time)
        }
        jdbc.connection.querySingle<TimeRow>("SELECT moment, offset FROM dates") shouldBe
            TimeRow(moment.toZonedDateTime(), Optional.of(time))

        val scalar = Jdbc(Column("moment", JDBCType.TIMESTAMP_WITH_TIMEZONE))
        every { scalar.result.getObject(1, OffsetDateTime::class.java) } returns moment
        scalar.connection.querySingle<OffsetDateTime>("SELECT moment FROM dates") shouldBe moment
        val timeScalar = Jdbc(Column("offset", JDBCType.TIME, "timetz"))
        every { timeScalar.result.getObject(1, OffsetTime::class.java) } returns time
        timeScalar.connection.querySingle<OffsetTime>("SELECT offset FROM dates") shouldBe time
    }

    @Test
    fun `big integers kotlin UUIDs value classes and optionals round trip through JDBC`() {
        val number = BigInteger("123456789012345678901234567890")
        val decimal = Jdbc(Column("value", JDBCType.NUMERIC))
        every { decimal.result.getBigDecimal(1) } returns BigDecimal(number)
        decimal.connection.execute("INSERT INTO numbers VALUES (:value)", "value" to number)
        verify { decimal.statement.setBigDecimal(1, BigDecimal(number)) }
        decimal.connection.querySingle<BigInteger>("SELECT value FROM numbers") shouldBe number

        val javaUuid = UUID.randomUUID()
        val uuid = javaUuid.toKotlinUuid()
        val ids = Jdbc(Column("id", JDBCType.OTHER, "uuid"))
        every { ids.result.getString(1) } returns javaUuid.toString()
        ids.connection.execute("INSERT INTO ids VALUES (:id)", "id" to uuid)
        verify { ids.statement.setObject(1, javaUuid) }
        ids.connection.querySingle<kotlin.uuid.Uuid>("SELECT id FROM ids") shouldBe uuid

        val accounts = Jdbc(Column("id", JDBCType.INTEGER), Column("nickname"))
        every { accounts.result.getInt(1) } returns 24
        every { accounts.result.getString(2) } returns "kat" andThen null
        accounts.connection.execute("INSERT INTO accounts VALUES (:id, :nickname)", "id" to AccountId(24), "nickname" to Optional.of("kat"))
        verify {
            accounts.statement.setInt(1, 24)
            accounts.statement.setString(2, "kat")
        }
        accounts.connection.querySingle<Account>("SELECT id, nickname FROM accounts") shouldBe Account(AccountId(24), Optional.of("kat"))
        accounts.connection.execute("INSERT INTO accounts VALUES (:nickname)", "nickname" to Optional.empty<String>())
        verify { accounts.statement.setObject(1, null) }
        accounts.connection.querySingle<Account>("SELECT id, nickname FROM accounts") shouldBe Account(AccountId(24), Optional.empty())
    }

    @Test
    fun `scoped sequences apply the fetch hint and close after a partial read`() {
        val jdbc = Jdbc(Column("name"))
        every { jdbc.result.getString(1) } returns "first"
        val mapper: (Row) -> String = { it.resultSet.getString(1) }

        jdbc.connection.withQuerySequence("SELECT name", fetchSize = 25, mapper = mapper) {
            verify(exactly = 0) { jdbc.result.next() }
            it.first()
        } shouldBe "first"
        verify { jdbc.statement.fetchSize = 25 }
        verify { jdbc.result.close() }
        verify { jdbc.statement.close() }

        jdbc.connection.withQuerySequence("SELECT name", mapper = mapper) { it.first() } shouldBe "first"
        verify { jdbc.statement.fetchSize = 0 }
    }

    @Test
    fun `SQLite temporal columns use their serialized offset or fall back to JDBC conversion`() {
        val jdbc = Jdbc(Column("moment", JDBCType.TIMESTAMP, "TIMESTAMP"), productName = "SQLite")
        val offset = OffsetDateTime.parse("2026-12-01T12:00:00+01:00")
        val timestamp = Timestamp.from(offset.toInstant())
        val utc = offset.withOffsetSameInstant(java.time.ZoneOffset.UTC)
        every { jdbc.result.getObject(1) } returns offset.toString() andThen "2026-12-01 11:00:00" andThen timestamp andThen null
        every { jdbc.result.getTimestamp(1) } returns timestamp andThen timestamp andThen null

        jdbc.connection.querySingleValue<OffsetDateTime>("SELECT moment") shouldBe offset
        repeat(2) {
            jdbc.connection.querySingleValue<OffsetDateTime>("SELECT moment") shouldBe utc
        }
        jdbc.connection.querySingleValue<Optional<OffsetDateTime>>("SELECT moment") shouldBe Optional.empty<OffsetDateTime>()

        val text = Jdbc(Column("moment"), productName = "SQLite")
        every { text.result.getString(1) } returns offset.toString()
        text.connection.querySingleValue<OffsetDateTime>("SELECT moment") shouldBe offset
        text.connection.querySingleValue<String>("SELECT moment") shouldBe offset.toString()
        verify(exactly = 0) { text.result.getObject(1) }
    }

    @Test
    fun `integral JDBC real numbers map exactly to BigInteger`() {
        val jdbc = Jdbc(Column("amount", JDBCType.DOUBLE))
        every { jdbc.result.getDouble(1) } returns 42.0 andThen 42.5
        jdbc.connection.querySingleValue<BigInteger>("SELECT amount") shouldBe BigInteger.valueOf(42)
        shouldThrow<KapperParseException> { jdbc.connection.querySingleValue<BigInteger>("SELECT amount") }
    }

    @Test
    fun `Kotlin UUID collections and arrays bind the native PostgreSQL UUID type`() {
        val jdbc = Jdbc()
        val id = UUID.randomUUID()
        val sqlArray = mockk<java.sql.Array>(relaxed = true)
        every { jdbc.statement.connection } returns jdbc.connection
        every { jdbc.connection.createArrayOf("uuid", any()) } returns sqlArray
        for (ids in listOf(listOf(id.toKotlinUuid(), null), listOf(id, null), arrayOf(id.toKotlinUuid(), null), arrayOf(id, null))) {
            jdbc.connection.execute("INSERT INTO t VALUES (:ids)", "ids" to ids)
        }
        verify(exactly = 4) { jdbc.connection.createArrayOf("uuid", match { it.contentEquals(arrayOf(id, null)) }) }
    }

    @Test
    fun `omitted record Optional is empty`() {
        val jdbc = Jdbc(Column("labels", JDBCType.ARRAY))
        val array = mockk<java.sql.Array>(relaxed = true)
        every { array.array } returns arrayOf("one")
        every { jdbc.result.getArray(1) } returns array
        jdbc.connection.querySingle<TagRecord>("SELECT labels") shouldBe TagRecord(listOf("one"), Optional.empty())
    }

    @Test
    fun `strict mapping rejects a missing required constructor column before reading any rows`() {
        val jdbc = Jdbc(Column("name"), row = false)
        shouldThrow<KapperMappingException> {
            Kapper.createInstance(strict = true).query(Defaults::class.java, jdbc.connection, "SELECT name", emptyMap())
        }.message shouldContain "non-optional constructor parameters are missing: [id]"
        verify(exactly = 0) { jdbc.result.next() }
    }

    @Test
    fun `value class conversion reports the column once`() {
        val jdbc = Jdbc(Column("duration"))
        every { jdbc.result.getString(1) } returns "not a duration"
        val failure =
            shouldThrow<KapperParseException> {
                jdbc.connection.querySingleValue<WrappedDuration>("SELECT duration")
            }
        Regex("column 'duration'").findAll(failure.message.orEmpty()).count() shouldBe 1
    }

    @Test
    fun `declared list nullability distinguishes null columns and elements`() {
        val jdbc = Jdbc(Column("labels", JDBCType.ARRAY))
        val array = mockk<java.sql.Array>(relaxed = true)
        every { array.array } returns arrayOf("one") andThen arrayOf("one", null)
        every { jdbc.result.getArray(1) } returns array andThen array andThen null

        jdbc.connection.querySingle<NonNullTags>("SELECT labels") shouldBe NonNullTags(listOf("one"))
        jdbc.connection.querySingle<AnyList>("SELECT labels") shouldBe AnyList(listOf("one", null))
        jdbc.connection.querySingle<NullableList>("SELECT labels") shouldBe NullableList(null)

        val idOnly = Jdbc(Column("id", JDBCType.INTEGER))
        every { idOnly.result.getInt(1) } returns 7
        idOnly.connection.querySingle<ConcreteList>("SELECT id") shouldBe ConcreteList(7)

        val concrete = Jdbc(Column("id", JDBCType.INTEGER), Column("labels", JDBCType.ARRAY))
        every { concrete.result.getInt(1) } returns 7
        every { concrete.result.getArray(2) } returns array
        every { array.array } returns arrayOf("one") andThen arrayOf("one", null)
        concrete.connection.querySingle<ConcreteList>("SELECT id, labels") shouldBe ConcreteList(7, FixedStringList(listOf("one")))
        shouldThrow<KapperMappingException> {
            concrete.connection.querySingle<ConcreteList>("SELECT id, labels")
        }.message shouldContain "non-null list element"
    }

    @Test
    fun `a vendor character array is normalized for registered readers`() {
        val kapper = Kapper.createInstance()
        kapper.converterRegistry.register(
            Code::class,
            object : Converter<Code> {
                override fun read(value: Any): Code = Code(value as String)

                override fun write(value: Code): Any = value.value
            },
            jdbcTypeName = "custom_code",
        )
        val jdbc = Jdbc(Column("code", JDBCType.OTHER, "custom_code"))
        every { jdbc.result.getObject(1) } returns charArrayOf('A', 'B')

        kapper.querySingle(CodedRow::class.java, jdbc.connection, "SELECT code", emptyMap()) shouldBe CodedRow(Code("AB"))

        kapper.converterRegistry.register(
            String::class,
            object : Converter<String> {
                override fun read(value: Any): String = (value as String).lowercase()

                override fun write(value: String): Any = value
            },
        )
        RegisteredAutoConverter(kapper.converterRegistry).convert(charArrayOf('A', 'B'), String::class.java) shouldBe "ab"
    }

    @Test
    fun `list nullability follows Kotlin type bounds and wrappers`() {
        val jdbc = Jdbc(Column("labels", JDBCType.ARRAY))
        val array = mockk<java.sql.Array>(relaxed = true)
        every { jdbc.result.getArray(1) } returns array
        every { array.array } returns arrayOf("one")
        jdbc.connection.querySingle<BoundedList<String>>("SELECT labels") shouldBe BoundedList(listOf("one"))
        jdbc.connection.querySingle<OptionalList>("SELECT labels") shouldBe OptionalList(Optional.of(listOf("one")))
        jdbc.connection.querySingle<WrappedList>("SELECT labels") shouldBe WrappedList(WrappedStrings(listOf("one")))

        every { array.array } returns arrayOf("one", null)
        shouldThrow<KapperMappingException> { jdbc.connection.querySingle<BoundedList<String>>("SELECT labels") }
        shouldThrow<KapperMappingException> { jdbc.connection.querySingle<OptionalList>("SELECT labels") }
        shouldThrow<KapperMappingException> { jdbc.connection.querySingle<WrappedList>("SELECT labels") }

        every { array.array } returns arrayOf(listOf("one"))
        jdbc.connection.querySingle<NestedList>("SELECT labels") shouldBe NestedList(listOf(listOf("one")))
        every { array.array } returns arrayOf(listOf("one", null))
        shouldThrow<KapperMappingException> { jdbc.connection.querySingle<NestedList>("SELECT labels") }
        shouldThrow<KapperMappingException> { jdbc.connection.querySingle<NullableNestedList>("SELECT labels") }

        every { array.array } returns arrayOf(listOf("one"), null)
        jdbc.connection.querySingle<NullableNestedList>("SELECT labels") shouldBe NullableNestedList(listOf(listOf("one"), null))
        jdbc.connection.querySingle<UnknownOptional>("SELECT labels") shouldBe UnknownOptional(Optional.of(listOf(listOf("one"), null)))

        every { jdbc.result.getArray(1) } returns null
        jdbc.connection.querySingle<WrappedList>("SELECT labels") shouldBe WrappedList(null)
        jdbc.connection.querySingle<RecursiveListRow>("SELECT labels") shouldBe RecursiveListRow(null)
    }

    @Test
    fun `SQL array parameters bind Kotlin value classes through their underlying type`() {
        val jdbc = Jdbc()
        every { jdbc.statement.connection } returns jdbc.connection
        every { jdbc.connection.createArrayOf("int4", any()) } returns mockk<java.sql.Array>(relaxed = true)
        val account = AccountId(24)

        jdbc.connection.execute("INSERT INTO accounts VALUES (:ids)", "ids" to listOf(account, null))
        jdbc.connection.execute("INSERT INTO accounts VALUES (:ids)", "ids" to arrayOf(null, account))
        verify { jdbc.connection.createArrayOf("int4", match { it.contentEquals(arrayOf(24, null)) }) }
        verify { jdbc.connection.createArrayOf("int4", match { it.contentEquals(arrayOf(null, 24)) }) }
    }
}
