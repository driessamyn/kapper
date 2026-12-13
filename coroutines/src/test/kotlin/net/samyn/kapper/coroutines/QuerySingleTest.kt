package net.samyn.kapper.coroutines

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import net.samyn.kapper.DbFlavour
import net.samyn.kapper.Field
import net.samyn.kapper.Kapper
import net.samyn.kapper.Mapper
import net.samyn.kapper.internal.extractFields
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.util.concurrent.Executors

@Isolated // uses static mocks for ResultSet::extractFields
class QuerySingleTest {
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

    private val statement = mockk<PreparedStatement>(relaxed = true)

    init {
        every { connection.prepareStatement(any()) } returns statement
        mockkStatic(ResultSet::extractFields)
        every { any<ResultSet>().extractFields(any()) } returns fields
        every { statement.executeQuery() } returns resultSet
        val mapper =
            mockk<Mapper<Hero>> {
                every { createInstance(any(), any()) } returns result
            }
        Kapper.mapperRegistry.registerIfAbsent(Hero::class.java, mapper)
    }

    data class Hero(val id: Int, val name: String)

    companion object {
        @AfterAll
        @JvmStatic
        fun tearDown() {
            unmockkAll()
        }
    }

    @Test
    fun `querySingle runs blocking work on the supplied dispatcher`() {
        var workerThread: Thread? = null
        val executor =
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "query-single-thread").also { workerThread = it }
            }
        val dispatcher = executor.asCoroutineDispatcher()
        try {
            var captured: Thread? = null
            every { statement.executeQuery() } answers {
                captured = Thread.currentThread()
                resultSet
            }

            val result =
                runBlocking {
                    connection.querySingle<Hero>(
                        queryTemplate,
                        "id" to 1,
                        context = dispatcher,
                    )
                }

            result shouldBe this.result
            captured shouldBe workerThread
        } finally {
            executor.shutdown()
        }
    }

    @Test
    fun `querySingle runs blocking work on the default dispatcher`() {
        val caller = Thread.currentThread()
        every { statement.executeQuery() } answers {
            (Thread.currentThread() !== caller) shouldBe true
            resultSet
        }
        val result =
            runBlocking {
                connection.querySingle<Hero>(
                    queryTemplate,
                    "id" to 1,
                )
            }

        result shouldBe this.result
    }

    @Test
    fun `querySingle accepts an explicit Kotlin class and binds named arguments`() {
        val mapped = runBlocking { connection.querySingle(Hero::class, queryTemplate, "id" to 1) }

        mapped shouldBe result
        verify { statement.setInt(1, 1) }
    }

    @Test
    fun `explicit class querySingle maps the cursor on the supplied dispatcher`() {
        val customResult = Hero(2, "Batman")
        var worker: Thread? = null
        val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable).also { worker = it } }
        executor.asCoroutineDispatcher().use { dispatcher ->
            val mapped =
                runBlocking {
                    connection.querySingle(Hero::class, queryTemplate, { _, columns ->
                        Thread.currentThread() shouldBe worker
                        columns shouldBe fields
                        customResult
                    }, "id" to 1, context = dispatcher)
                }

            mapped shouldBe customResult
            verify { statement.setInt(1, 1) }
        }
    }

    @Test
    fun `reified custom querySingle returns null without invoking the mapper for an empty result`() {
        val emptyResult = mockk<ResultSet>(relaxed = true)
        every { emptyResult.next() } returns false
        every { statement.executeQuery() } returns emptyResult
        runBlocking {
            connection.querySingle<Hero>(queryTemplate, { _, _ -> error("Empty results must not be mapped") }, "id" to 1)
        } shouldBe null
    }

    @Test
    fun `explicit class custom querySingle uses the default dispatcher`() {
        val customResult = Hero(2, "Batman")
        val caller = Thread.currentThread()
        val mapped =
            runBlocking {
                connection.querySingle(Hero::class, queryTemplate, { _, _ ->
                    (Thread.currentThread() !== caller) shouldBe true
                    customResult
                }, "id" to 1)
            }
        mapped shouldBe customResult
    }
}
