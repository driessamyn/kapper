@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)
@file:JvmSynthetic

package net.samyn.kapper.internal

import net.samyn.kapper.ConverterRegistry
import net.samyn.kapper.Field
import net.samyn.kapper.KapperMappingException
import net.samyn.kapper.KapperUnsupportedOperationException
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType
import java.math.BigDecimal
import java.math.BigInteger
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.Period
import java.time.Year
import java.time.YearMonth
import java.time.ZonedDateTime
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KProperty1
import kotlin.reflect.full.declaredMemberProperties
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.isAccessible
import kotlin.reflect.jvm.javaType
import kotlin.time.toKotlinInstant
import kotlin.uuid.Uuid
import kotlin.uuid.toJavaUuid
import kotlin.uuid.toKotlinUuid

internal data class VendorValue(val value: Any, val field: Field)

internal data class JdbcArrayValue(val elements: List<*>, val elementTypeName: String?)

internal fun unsupportedJdbcType(field: Field) =
    KapperUnsupportedOperationException(
        "Conversion of field[${field.columnIndex}] from type ${field.typeName} is not supported. " +
            "Register a converter for the target type in Kapper's ConverterRegistry.",
    )

internal fun parseVector(value: String): FloatArray {
    val text = value.trim()
    if (!text.startsWith('[') || !text.endsWith(']')) {
        throw KapperMappingException("Invalid vector value '$value'. Expected bracketed comma-separated floats.")
    }
    val elements = text.substring(1, text.lastIndex).trim()
    if (elements.isEmpty()) return floatArrayOf()
    return elements.split(',').map {
        it.toFloatOrNull() ?: throw KapperMappingException("Invalid float '$it' in vector value '$value'.")
    }.toFloatArray()
}

private fun Any.asText(): String = (if (this is CharArray) concatToString() else toString()).trimEnd()

internal val additionalConverters: Map<Class<*>, (Any) -> Any> =
    mapOf(
        OffsetDateTime::class.java to { OffsetDateTime.parse(it.asText().replace(' ', 'T')) },
        ZonedDateTime::class.java to {
            if (it is OffsetDateTime) it.toZonedDateTime() else ZonedDateTime.parse(it.asText().replace(' ', 'T'))
        },
        OffsetTime::class.java to { OffsetTime.parse(it.asText()) },
        BigInteger::class.java to {
            if (it is Number) it.asText().toBigDecimal().toBigIntegerExact() else it.asText().toBigInteger()
        },
        Duration::class.java to { Duration.parse(it.asText()) },
        Period::class.java to { Period.parse(it.asText()) },
        Year::class.java to { Year.parse(it.asText()) },
        YearMonth::class.java to { YearMonth.parse(it.asText()) },
        kotlin.time.Instant::class.java to {
            if (it is Instant) it.toKotlinInstant() else kotlin.time.Instant.parse(it.asText())
        },
        Uuid::class.java to { convertUUID(if (it is String) it.trimEnd() else it).toKotlinUuid() },
    )

private data class ValueClassAccess(
    val constructor: KFunction<*>,
    val property: KProperty1<Any, *>,
    val underlyingType: Class<*>,
    val elementType: Type?,
)

private val valueClassAccess = ConcurrentHashMap<KClass<*>, ValueClassAccess>()

@Suppress("UNCHECKED_CAST")
private fun valueClassAccess(type: KClass<*>): ValueClassAccess =
    valueClassAccess.computeIfAbsent(type) {
        val constructor = requireNotNull(it.primaryConstructor)
        val parameter = constructor.parameters.single()
        val property = it.declaredMemberProperties.single { member -> member.name == parameter.name }
        val underlyingType = (parameter.type.classifier as? KClass<*>)?.javaObjectType ?: Any::class.java
        property.isAccessible = true
        constructor.isAccessible = true
        ValueClassAccess(constructor, property as KProperty1<Any, *>, underlyingType, parameter.type.javaType.elementType())
    }

internal fun convertValueClass(
    value: Any,
    type: KClass<*>,
    context: ColumnContext?,
    converter: AutoConverter,
): Any {
    val access = valueClassAccess(type)
    return requireNotNull(access.constructor.call(converter.convertMappedValue(value, access.underlyingType, context, access.elementType)))
}

internal fun Type?.rawClass(): Class<*>? =
    when (this) {
        is Class<*> -> this
        is ParameterizedType -> rawType as? Class<*>
        is WildcardType -> upperBounds.singleOrNull()?.takeUnless { it == Any::class.java }.rawClass()
        else -> null
    }

internal fun Type?.elementType(): Type? =
    when (this) {
        is ParameterizedType -> actualTypeArguments.singleOrNull()
        is WildcardType -> upperBounds.singleOrNull().elementType()
        else -> null
    }

internal fun Any.registeredReaderValue(): Any =
    when (this) {
        is VendorValue -> value.registeredReaderValue()
        is CharArray -> concatToString().trimEnd()
        else -> this
    }

internal fun AutoConverter.convertMappedValue(
    value: Any?,
    target: Class<*>,
    context: ColumnContext?,
    elementType: Type? = null,
): Any? {
    val jdbcValue = if (value is JdbcArrayValue) value.elements else value
    if (jdbcValue != null && this is RegisteredAutoConverter) {
        reader(target, context)?.let { reader ->
            return withConversionContext(context) { reader.read(jdbcValue.registeredReaderValue()) }
        }
    }
    if (target == Optional::class.java) {
        val content = if (value is Optional<*>) value.orElse(null) else value
        val elementClass = elementType.rawClass()
        if (elementClass != null) {
            return Optional.ofNullable(convertMappedValue(content, elementClass, context, elementType.elementType()))
        }
        if (content is VendorValue) throw unsupportedJdbcType(content.field)
        return Optional.ofNullable(if (content is JdbcArrayValue) content.elements else content)
    }
    if (value == null) return null
    if (value is VendorValue) return convert(value, target, context)
    val boxedTarget = if (target.isPrimitive) target.kotlin.javaObjectType else target
    if (List::class.java.isAssignableFrom(boxedTarget)) {
        val elements =
            if (jdbcValue is FloatArray && context?.field?.typeName.equals("vector", true)) jdbcValue.toList() else jdbcValue
        if (elements is List<*>) {
            val elementClass = elementType.rawClass() ?: return elements.asMappedList(boxedTarget)
            val nestedType = elementType.elementType()
            val elementContext =
                if (value is JdbcArrayValue && context != null) {
                    context.copy(field = value.elementTypeName?.let { context.field?.copy(typeName = it) })
                } else {
                    context
                }
            val hasReader = this is RegisteredAutoConverter && reader(elementClass, elementContext) != null
            if (nestedType == null && !hasReader && elements.all { it == null || elementClass.isInstance(it) }) {
                return elements.asMappedList(boxedTarget)
            }
            return elements.map { convertMappedValue(it, elementClass, elementContext, nestedType) }.asMappedList(boxedTarget)
        }
    }
    // Built-ins retain the original value when it already has the requested type.
    if (boxedTarget.isInstance(jdbcValue)) return jdbcValue
    return convert(value, target, context)
}

private fun List<*>.asMappedList(target: Class<*>): Any {
    if (target.isInstance(this)) return this
    return try {
        target.getConstructor(Collection::class.java).newInstance(this)
    } catch (e: ReflectiveOperationException) {
        throw KapperMappingException("Cannot construct ${target.name} from a JDBC list. Use List or register a converter.", e)
    }
}

@Suppress("UNCHECKED_CAST")
internal fun jdbcParameterValue(
    value: Any?,
    registry: ConverterRegistry,
): Any? =
    when (value) {
        null -> null
        else -> {
            val converter = registry.get(value.javaClass)
            if (converter != null) {
                converter.write(value)
            } else {
                when (value) {
                    is Enum<*> -> value.name
                    is Optional<*> -> jdbcParameterValue(value.orElse(null), registry)
                    is Uuid -> value.toJavaUuid()
                    is Collection<*> ->
                        if (value.any(::needsArrayElementConversion)) value.map { jdbcArrayElement(it, registry) } else value
                    is Array<*> ->
                        if (value.any(::needsArrayElementConversion)) Array(value.size) { jdbcArrayElement(value[it], registry) } else value
                    is BigInteger -> BigDecimal(value)
                    is ZonedDateTime, is Duration, is Period, is Year, is YearMonth, is kotlin.time.Instant -> value.toString()
                    else ->
                        if (value.javaClass.isAnnotationPresent(JvmInline::class.java)) {
                            jdbcParameterValue(
                                valueClassAccess(value::class).property.get(value),
                                registry,
                            )
                        } else {
                            value
                        }
                }
            }
        }
    }

private fun needsArrayElementConversion(value: Any?): Boolean =
    value != null && (value is Uuid || value.javaClass.isAnnotationPresent(JvmInline::class.java))

private fun jdbcArrayElement(
    value: Any?,
    registry: ConverterRegistry,
): Any? = if (needsArrayElementConversion(value)) jdbcParameterValue(value, registry) else value
