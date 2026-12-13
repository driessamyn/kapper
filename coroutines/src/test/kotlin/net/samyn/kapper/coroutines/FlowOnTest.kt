package net.samyn.kapper.coroutines

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import net.samyn.kapper.DbFlavour
import net.samyn.kapper.Field
import net.samyn.kapper.internal.executeQuery
import net.samyn.kapper.internal.extractFields
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import java.sql.Connection
import java.sql.ResultSet
import java.util.concurrent.Executors

@Isolated // uses static mocks for Connection::executeQuery and ResultSet::extractFields
class FlowOnTest {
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

    init {
        mockkStatic(Connection::executeQuery)
        mockkStatic(ResultSet::extractFields)
        every { resultSet.extractFields(any()) } returns fields
        every { connection.executeQuery(any(), any(), any()) } returns resultSet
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
    fun `flow runs on the supplied dispatcher`() {
        var workerThread: Thread? = null
        val executor =
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "flow-thread").also { workerThread = it }
            }
        val dispatcher = executor.asCoroutineDispatcher()
        try {
            var captured: Thread? = null
            var queryThread: Thread? = null
            every { connection.executeQuery(any(), any(), any()) } answers {
                queryThread = Thread.currentThread()
                resultSet
            }
            val mapper: (ResultSet, Map<String, Field>) -> Hero = { _, _ ->
                captured = Thread.currentThread()
                result
            }

            val items =
                runBlocking {
                    connection.queryAsFlow<Hero>(
                        queryTemplate,
                        mapper,
                        "id" to 1,
                        context = dispatcher,
                    ).toList()
                }

            items shouldBe listOf(result)
            captured shouldBe workerThread
            queryThread shouldBe workerThread
        } finally {
            executor.shutdown()
        }
    }

    @Test
    fun `flow runs on the default dispatcher`() {
        val caller = Thread.currentThread()
        var worker: Thread? = null
        val mapper: (ResultSet, Map<String, Field>) -> Hero = { _, _ ->
            worker = Thread.currentThread()
            result
        }

        val items =
            runBlocking {
                connection.queryAsFlow<Hero>(
                    queryTemplate,
                    mapper,
                    "id" to 1,
                ).toList()
            }

        items shouldBe listOf(result)
        (worker != null && worker !== caller) shouldBe true
    }
}
