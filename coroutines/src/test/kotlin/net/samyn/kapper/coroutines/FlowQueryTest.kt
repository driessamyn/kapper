package net.samyn.kapper.coroutines

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import net.samyn.kapper.Converter
import net.samyn.kapper.DbFlavour
import net.samyn.kapper.Field
import net.samyn.kapper.Kapper
import net.samyn.kapper.KapperMappingException
import net.samyn.kapper.KapperQueryException
import net.samyn.kapper.Mapper
import net.samyn.kapper.internal.Query
import net.samyn.kapper.internal.executeQuery
import net.samyn.kapper.internal.extractFields
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import java.util.Optional

@Isolated // uses static mocks for Connection::executeQuery and ResultSet::extractFields
class FlowQueryTest {
    private val fields =
        mapOf(
            "id" to Field(1, java.sql.JDBCType.INTEGER, "id", DbFlavour.UNKNOWN),
            "name" to Field(1, java.sql.JDBCType.VARCHAR, "name", DbFlavour.UNKNOWN),
        )
    private val result = Hero(1, "Superman")
    private val resultSet =
        mockk<ResultSet>(relaxed = true) {
            every { next() } returns true andThen false
        }
    private val queryTemplate = "SELECT * FROM super_heroes where id = :id"
    private val connection = mockk<Connection>(relaxed = true)
    private val mapper: (ResultSet, Map<String, Field>) -> Hero =
        mockk<(ResultSet, Map<String, Field>) -> Hero>()

    init {
        mockkStatic(Connection::executeQuery)
        mockkStatic(ResultSet::extractFields)
        every { resultSet.extractFields(any()) } returns fields
        every { connection.executeQuery(any(), any(), any()) } returns resultSet
        every { mapper.invoke(resultSet, fields) } returns result
    }

    data class Hero(val id: Int, val name: String)

    class HeroCode(val value: String)

    companion object {
        @AfterAll
        @JvmStatic
        fun tearDown() {
            unmockkAll()
        }
    }

    @Test
    fun `when flow is never collected nothing is executed`() {
        // creating the flow must not touch the database: no statement, no result set
        connection.queryAsFlow<Hero>(
            queryTemplate,
            mapper,
            "id" to 1,
        )
        verify(exactly = 0) { connection.executeQuery(any(), any(), any()) }
        verify(exactly = 0) { resultSet.close() }
    }

    @Test
    fun `when query emit each row as a flow item`() {
        runBlocking {
            connection.queryAsFlow<Hero>(
                queryTemplate,
                mapper,
                "id" to 1,
            ).toList() shouldBe listOf(result)
        }
    }

    @Test
    fun `when query with automapper emit each row as a flow item`() {
        val mapper =
            mockk<Mapper<Hero>> {
                every { createInstance(any(), any()) } returns result
            }
        Kapper.mapperRegistry.registerIfAbsent(Hero::class.java, mapper)
        runBlocking {
            connection.queryAsFlow<Hero>(
                queryTemplate,
                "id" to 1,
            ).toList() shouldBe listOf(result)
        }
    }

    @Test
    fun `automatic flow uses registered scalar converters without caching the selection`() {
        val registry = Kapper.converterRegistry
        registry.register(
            HeroCode::class,
            object : Converter<HeroCode> {
                override fun read(value: Any): HeroCode = HeroCode((value as String).removePrefix("hero:"))

                override fun write(value: HeroCode): Any = "hero:${value.value}"
            },
        )
        try {
            every { resultSet.metaData.columnCount } returns 1
            every { resultSet.extractFields(any()) } returns mapOf("name" to fields.getValue("name"))
            every { resultSet.getString(1) } returns "hero:superman"
            runBlocking {
                connection.queryAsFlow<HeroCode>("SELECT name").toList().single().value shouldBe "superman"
            }
        } finally {
            registry.unregister(HeroCode::class)
        }
        shouldThrow<KapperMappingException> { connection.queryAsFlow<HeroCode>("SELECT name") }
    }

    @Test
    fun `automatic scalar flow rejects multiple columns even without rows`() {
        every { resultSet.metaData.columnCount } returns 2
        every { resultSet.next() } returns false
        runBlocking {
            shouldThrow<KapperMappingException> { connection.queryAsFlow<String>("SELECT id, name").toList() }
        }
        verify { resultSet.close() }
    }

    @Test
    fun `automatic scalar flow maps the optional element type`() {
        every { resultSet.metaData.columnCount } returns 1
        every { resultSet.extractFields(any()) } returns mapOf("value" to Field(1, java.sql.JDBCType.BIGINT, "BIGINT", DbFlavour.UNKNOWN))
        every { resultSet.getLong(1) } returns 7L
        runBlocking {
            connection.queryAsFlow<Optional<Int>>("SELECT value").toList() shouldBe listOf(Optional.of(7))
        }
    }

    @Test
    fun `automatic scalar flow wraps metadata access failures`() {
        val sqlFailure = SQLException("Driver cannot read column count")
        every { resultSet.metaData.columnCount } throws sqlFailure
        runBlocking {
            val thrown =
                shouldThrow<KapperQueryException> {
                    connection.queryAsFlow<String>("SELECT name").toList()
                }
            generateSequence(thrown as Throwable?) { it.cause }.last() shouldBe sqlFailure
        }
        verify { resultSet.close() }
    }

    @Test
    fun `when query emit close after collection`() {
        runBlocking {
            connection.queryAsFlow<Hero>(
                queryTemplate,
                mapper,
                "id" to 1,
            ).collect {}
        }
        verify { resultSet.close() }
    }

    @Test
    fun `when except close`() {
        val ex = Exception("test")
        runBlocking {
            try {
                connection.queryAsFlow<Hero>(
                    queryTemplate,
                    mapper,
                    "id" to 1,
                ).collect {
                    throw ex
                }
            } catch (e: Exception) {
                e shouldBe ex
            }
        }
        verify { resultSet.close() }
    }

    @Test
    fun `when cancel close`() {
        // never finish the queryAsFlow
        every { resultSet.next() } returns true
        runBlocking {
            var count = 0
            val job =
                async {
                    connection.queryAsFlow<Hero>(
                        queryTemplate,
                        mapper,
                        "id" to 1,
                    ).collect {
                        // cancel after 10 items
                        count++
                        if (count > 10) cancel()
                        println("Hero $count $it")
                    }
                }
            println("Waiting to be cancelled")
            job.join()
        }
        verify { resultSet.close() }
    }

    @Test
    fun `when result throws rethrow`() {
        val ex = SQLException("test")
        every { resultSet.next() } throws ex
        runBlocking {
            val thrown =
                shouldThrow<KapperQueryException> {
                    connection.queryAsFlow<Hero>(
                        queryTemplate,
                        mapper,
                        "id" to 1,
                    ).collect {}
                }
            // The flow body runs on the flowOn dispatcher, so the exception crosses a coroutine
            // boundary. When JVM assertions are enabled, kotlinx.coroutines' stack-trace recovery
            // replaces it with a copy chained to the original, so assert on the root cause.
            generateSequence(thrown as Throwable?) { it.cause }.last() shouldBe ex
        }
    }

    @Test
    fun `when sql blank throw`() {
        runBlocking {
            shouldThrow<IllegalArgumentException> {
                connection.queryAsFlow<Hero>(
                    "",
                    mapper,
                    "id" to 1,
                ).collect {}
            }
        }
    }

    @Test
    fun `when fetchsize set`() {
        runBlocking {
            connection.queryAsFlow<Hero>(
                queryTemplate,
                mapper,
                "id" to 1,
                fetchSize = 10,
            ).toList()
        }
        verify { connection.executeQuery(any(), any(), 10) }
    }

    @Test
    fun `when fetchsize not set use default`() {
        runBlocking {
            connection.queryAsFlow<Hero>(
                queryTemplate,
                mapper,
                "id" to 1,
            ).toList()
        }
        verify { connection.executeQuery(any(), any(), 1000) }
    }

    @Test
    fun `six-argument queryFlow delegates to the context-aware implementation`() {
        val caller = Thread.currentThread()
        var worker: Thread? = null
        val recordingMapper: (ResultSet, Map<String, Field>) -> Hero = { rs, fields ->
            worker = Thread.currentThread()
            mapper(rs, fields)
        }
        runBlocking {
            queryFlow(connection, Query(queryTemplate), mapOf("id" to 1), 1000, recordingMapper, queryTemplate)
                .toList() shouldBe listOf(result)
        }
        (worker != null && worker !== caller) shouldBe true
        verify { connection.executeQuery(Query(queryTemplate), mapOf("id" to 1), 1000) }
    }
}
