package net.samyn.kapper.internal.automapper

import net.samyn.kapper.ConverterRegistry
import net.samyn.kapper.Field
import net.samyn.kapper.Kapper
import net.samyn.kapper.KapperMappingException
import net.samyn.kapper.Mapper
import net.samyn.kapper.internal.AutoConverter
import net.samyn.kapper.internal.ColumnContext
import net.samyn.kapper.internal.RegisteredAutoConverter
import net.samyn.kapper.internal.convertMappedValue
import net.samyn.kapper.internal.isScalarType
import net.samyn.kapper.internal.rawClass
import java.lang.reflect.Type
import java.sql.ResultSet
import java.sql.ResultSetMetaData
import java.util.Optional
import kotlin.reflect.KType
import kotlin.reflect.jvm.javaType
import kotlin.reflect.typeOf

fun <T : Any> createAutoMapper(clazz: Class<T>): Mapper<T> = createAutoMapper(clazz, Kapper.converterRegistry, strict = false)

internal fun <T : Any> createAutoMapper(
    clazz: Class<T>,
    registry: ConverterRegistry,
    strict: Boolean,
): Mapper<T> {
    val converter = RegisteredAutoConverter(registry)
    val fieldsConverter = FieldsConverter(sqlTypesConverter(registry))
    if (clazz == Map::class.java) {
        @Suppress("UNCHECKED_CAST")
        return Mapper { rs, fields -> fields.mapValues { (_, field) -> rs.getObject(field.columnIndex) } as T }
    }
    if (clazz.kotlin.isData) {
        val mapper = KotlinDataClassMapper(clazz, converter, sqlTypesConverter(registry))
        return if (strict) StrictMapper(mapper, mapper::validate) else mapper
    }
    if (clazz.isRecord) {
        val mapper = RecordMapper(clazz, converter, fieldsConverter)
        return if (strict) StrictMapper(mapper, mapper::validate) else mapper
    }
    if (isScalarType(clazz) || clazz == Optional::class.java) {
        return ScalarMapper(clazz, converter, fieldsConverter)
    }
    throw KapperMappingException(
        "Cannot create auto mapper for class ${clazz.name}. " +
            "Use a data class, record, supported scalar type, or a custom mapper.",
    )
}

private class StrictMapper<T : Any>(
    val delegate: Mapper<T>,
    private val validateFields: (Map<String, Field>) -> Unit,
) : ValidatingMapper<T>, Mapper<T> by delegate {
    override fun validate(
        metadata: ResultSetMetaData,
        fields: Map<String, Field>,
    ) {
        val labels = (1..metadata.columnCount).map(metadata::getColumnLabel)
        val duplicates = labels.groupBy { it.normalisedColumnName() }.values.filter { it.size > 1 }
        if (duplicates.isNotEmpty()) {
            throw KapperMappingException("Duplicate result column labels: ${duplicates.flatten().distinct().joinToString()}.")
        }
        validateFields(fields)
    }
}

internal interface ValidatingMapper<T : Any> : Mapper<T> {
    fun validate(
        metadata: ResultSetMetaData,
        fields: Map<String, Field>,
    )
}

@JvmSynthetic
fun <T : Any> asMappingFunction(mapper: Mapper<T>): (ResultSet, Map<String, Field>) -> T =
    if (mapper is ValidatingMapper<T>) MappingFunction(mapper) else asRowMapper(mapper)

@JvmSynthetic
fun ResultSet.validateMapping(
    mapper: (ResultSet, Map<String, Field>) -> Any,
    fields: Map<String, Field>,
) {
    (mapper as? MappingFunction<*>)?.validate(this, fields)
}

private class MappingFunction<T : Any>(private val mapper: ValidatingMapper<T>) : (ResultSet, Map<String, Field>) -> T {
    fun validate(
        rs: ResultSet,
        fields: Map<String, Field>,
    ) = mapper.validate(rs.metaData, fields)

    fun bind(fields: Map<String, Field>): (ResultSet) -> T {
        val delegate = (mapper as? StrictMapper<T>)?.delegate
        return if (delegate is KotlinDataClassMapper<T>) delegate.bind(fields) else { rs -> mapper.createInstance(rs, fields) }
    }

    override fun invoke(
        rs: ResultSet,
        fields: Map<String, Field>,
    ): T = mapper.createInstance(rs, fields)
}

internal class ScalarMapper<T : Any>(
    private val clazz: Class<T>,
    private val converter: AutoConverter,
    private val fieldsConverter: FieldsConverter,
    private val elementType: Type? = null,
) : ValidatingMapper<T> {
    override fun validate(
        metadata: ResultSetMetaData,
        fields: Map<String, Field>,
    ) {
        val count = metadata.columnCount
        if (count != 1) throw KapperMappingException("Scalar mapping requires exactly one column, but the query returned $count.")
    }

    override fun createInstance(
        resultSet: ResultSet,
        fields: Map<String, Field>,
    ): T {
        val (label, field) = fields.entries.single()
        val jdbcTarget = if (clazz == Optional::class.java) elementType.rawClass() else clazz
        val value = fieldsConverter.read(resultSet, field, jdbcTarget)
        @Suppress("UNCHECKED_CAST")
        return (converter.convertMappedValue(value, clazz, ColumnContext(label, field), elementType) as T?)
            ?: throw KapperMappingException("Cannot map SQL NULL in column '$label' to scalar ${clazz.name}.")
    }
}

internal fun validateUnmatchedColumns(
    fields: Map<String, Field>,
    constructorNames: Set<String>,
) {
    val unmatched = fields.keys.filter { it.normalisedColumnName() !in constructorNames }
    if (unmatched.isNotEmpty()) {
        throw KapperMappingException("Unmatched result columns: ${unmatched.joinToString()}.")
    }
}

internal fun <T : Any> createScalarMapper(
    clazz: Class<T>,
    registry: ConverterRegistry,
    elementType: Type? = null,
): Mapper<T> = ScalarMapper(clazz, RegisteredAutoConverter(registry), FieldsConverter(sqlTypesConverter(registry)), elementType)

internal fun <T : Any> scalarMappingFunction(clazz: Class<T>): (ResultSet, Map<String, Field>) -> T =
    asMappingFunction(createScalarMapper(clazz, Kapper.converterRegistry))

/** Keeps the element type available at reified entry points. Class-based lookups use raw JDBC values. */
@JvmSynthetic
inline fun <reified T : Any> genericScalarMappingFunction(forceScalar: Boolean = false): ((ResultSet, Map<String, Field>) -> T)? =
    if (T::class == Optional::class || T::class == List::class) {
        genericScalarMappingFunction(T::class.java, typeOf<T>(), forceScalar)
    } else {
        null
    }

@PublishedApi
internal fun <T : Any> genericScalarMappingFunction(
    clazz: Class<T>,
    type: KType,
    forceScalar: Boolean,
): (ResultSet, Map<String, Field>) -> T {
    val converters = Kapper.converterRegistry
    if (!forceScalar) {
        Kapper.mapperRegistry.registered(clazz)?.let { return asMappingFunction(it) }
    }
    val elementType = type.arguments.singleOrNull()?.type?.javaType
    return asMappingFunction(createScalarMapper(clazz, converters, elementType))
}

@PublishedApi
internal fun <T : Any> bindRowMapper(
    mapper: (ResultSet, Map<String, Field>) -> T,
    fields: Map<String, Field>,
): (ResultSet) -> T =
    when (mapper) {
        is KotlinDataClassMapper<T> -> mapper.bind(fields)
        is MappingFunction<T> -> mapper.bind(fields)
        else -> { row -> mapper(row, fields) }
    }
