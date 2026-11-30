package net.samyn.kapper.nativeimage

import net.samyn.kapper.querySingle
import java.sql.DriverManager

data class NativeImageSmokeRow(val id: Int, val name: String = "default")

fun main() {
    DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
        val row = connection.querySingle<NativeImageSmokeRow>("SELECT :id AS id", "id" to 42)
        check(row == NativeImageSmokeRow(42, "default")) { "Unexpected result: $row" }
        val record = connection.querySingle<NativeImageSmokeRecord>("SELECT 42 AS id")
        check(record == NativeImageSmokeRecord(42)) { "Unexpected result: $record" }
    }
}
