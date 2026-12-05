package net.samyn.kapper

import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass

/**
 * Converts between a non-null JDBC value and an application value. SQL NULL handling
 * belongs to Kapper. [write] must return a value suitable for JDBC parameter binding.
 */
interface Converter<T : Any> {
    fun read(value: Any): T

    fun write(value: T): Any
}

/**
 * Thread-safe registry of application converters. A converter may be scoped to a database
 * type name (case-insensitive) on reads. Writes look up converters by the runtime class.
 */
class ConverterRegistry {
    private data class Entry(val converter: Converter<*>, val jdbcTypeName: String?)

    private val entries = ConcurrentHashMap<Class<*>, Entry>()

    /** Registers or replaces the converter for [type]. */
    @JvmOverloads
    fun <T : Any> register(
        type: Class<T>,
        converter: Converter<T>,
        jdbcTypeName: String? = null,
    ) {
        entries[type.boxed()] = Entry(converter, jdbcTypeName?.lowercase())
    }

    fun <T : Any> register(
        type: KClass<T>,
        converter: Converter<T>,
        jdbcTypeName: String? = null,
    ) {
        register(type.javaObjectType, converter, jdbcTypeName)
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(type: Class<T>): Converter<T>? = entries[type.boxed()]?.converter as Converter<T>?

    fun <T : Any> get(type: KClass<T>): Converter<T>? = get(type.javaObjectType)

    /** Returns whether a user converter was removed. */
    fun unregister(type: Class<*>): Boolean = entries.remove(type.boxed()) != null

    fun unregister(type: KClass<*>): Boolean = unregister(type.javaObjectType)

    /** Removes the user converters. Built-in conversions remain available. */
    fun clear() = entries.clear()

    internal fun hasScopedReaders(): Boolean = entries.values.any { it.jdbcTypeName != null }

    internal fun handles(jdbcTypeName: String): Boolean =
        entries.values.any { it.jdbcTypeName == null || it.jdbcTypeName == jdbcTypeName.lowercase() }

    internal fun reader(
        type: Class<*>,
        jdbcTypeName: String?,
    ): Converter<*>? {
        val entry = entries[type.boxed()] ?: return null
        return entry.converter.takeIf { entry.jdbcTypeName == null || entry.jdbcTypeName == jdbcTypeName?.lowercase() }
    }
}

private fun Class<*>.boxed(): Class<*> = if (isPrimitive) kotlin.javaObjectType else this
