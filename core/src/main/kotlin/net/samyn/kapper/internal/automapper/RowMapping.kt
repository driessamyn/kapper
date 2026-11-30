@file:JvmSynthetic

package net.samyn.kapper.internal.automapper

import net.samyn.kapper.Field
import net.samyn.kapper.Mapper
import java.sql.ResultSet

fun <T : Any> asRowMapper(mapper: Mapper<T>): (ResultSet, Map<String, Field>) -> T =
    if (mapper is KotlinDataClassMapper<T>) mapper else mapper::createInstance

inline fun <T : Any> ResultSet.forEachMappedRow(
    fields: Map<String, Field>,
    noinline mapper: (ResultSet, Map<String, Field>) -> T,
    consume: (T) -> Unit,
) {
    if (!next()) return
    val mapRow = if (mapper is KotlinDataClassMapper<T>) mapper.bind(fields) else { row: ResultSet -> mapper(row, fields) }
    do {
        consume(mapRow(this))
    } while (next())
}
