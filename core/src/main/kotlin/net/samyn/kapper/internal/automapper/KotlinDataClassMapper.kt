@file:JvmSynthetic

package net.samyn.kapper.internal.automapper

import net.samyn.kapper.Field
import net.samyn.kapper.KapperMappingException
import net.samyn.kapper.Mapper
import net.samyn.kapper.internal.AutoConverter
import net.samyn.kapper.internal.ColumnContext
import net.samyn.kapper.internal.autoConverter
import net.samyn.kapper.internal.convert
import java.sql.ResultSet
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KParameter
import kotlin.reflect.KType
import kotlin.reflect.full.isSubtypeOf
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.full.starProjectedType

private data class ReflectionData<T : Any>(
    val constructor: KFunction<T>,
    val properties: Map<String, PropertyData<T>>,
)

private data class PropertyData<T : Any>(
    val kProp: KParameter,
    val isOptional: Boolean,
    val type: KClass<T>,
    val javaType: Class<*> = type.javaObjectType,
    val listElementType: KClass<*>? = null,
)

/**
 * True if [type] is (or is a subtype of) [kotlin.collections.List].
 */
private fun KClass<*>.isList() = this == List::class || this.starProjectedType.run { isSubtypeOf(List::class.starProjectedType) }

/**
 * Returns the element type class of a [List] property type, or null if the type is not a list.
 * e.g. `List<Int>` returns `Int::class`, `List<Int?>` returns `Int::class`.
 */
private fun KType.listElementClass(): KClass<*>? {
    val classifier = this.classifier as? KClass<*> ?: return null
    if (!classifier.isList()) return null
    val elementType = this.arguments.firstOrNull()?.type ?: return null
    // unwrap nullable element types like Int?
    return elementType.classifier as? KClass<*>
}

private data class ColumnBinding<T : Any>(
    val valueIndex: Int,
    val property: PropertyData<T>,
    val context: ColumnContext,
)

private val reflectionCache = ConcurrentHashMap<Class<*>, ReflectionData<Any>>()

/**
 * Automatically map database records to Kotlin data classes.
 */
class KotlinDataClassMapper<T : Any>(
    private val clazz: Class<T>,
    private val typesConverter: AutoConverter = autoConverter,
    private val sqlConverter: SQLTypesConverter = sqlTypesConverter,
) : Mapper<T>, (ResultSet, Map<String, Field>) -> T {
    // Cast needed due to type erasure
    @Suppress("UNCHECKED_CAST")
    private val reflectionData: ReflectionData<T> =
        reflectionCache.computeIfAbsent(clazz) {
            val constructor =
                it.kotlin.primaryConstructor
                    ?: throw KapperMappingException("No primary constructor found for ${it.name}")
            val properties =
                constructor.parameters.associate { p ->
                    p.name.normalisedColumnName() to
                        PropertyData(
                            p,
                            p.isOptional,
                            p.type.classifier as KClass<T>,
                            listElementType = p.type.listElementClass(),
                        )
                } as Map<String, PropertyData<Any>>
            ReflectionData(constructor, properties)
        } as ReflectionData<T>

    fun bind(fields: Map<String, Field>): (ResultSet) -> T {
        val columns = fields.entries.toList()
        val columnsByName = columns.withIndex().associate { (index, entry) -> entry.key.normalisedColumnName() to index }
        val missing = mutableListOf<String>()
        val bindings =
            reflectionData.properties.mapNotNull { (name, property) ->
                val index = columnsByName[name]
                if (index == null) {
                    if (!property.isOptional) missing.add(name)
                    null
                } else {
                    val (label, field) = columns[index]
                    ColumnBinding(index, property, ColumnContext(label, field))
                }
            }

        val allParametersBound = bindings.size == reflectionData.constructor.parameters.size
        return { resultSet ->
            val values = Array(columns.size) { sqlConverter.convert(columns[it].value, resultSet) }
            if (allParametersBound) {
                val args =
                    Array(bindings.size) {
                        val binding = bindings[it]
                        convert(values[binding.valueIndex], binding)
                    }
                reflectionData.constructor.call(*args)
            } else {
                val args = mutableMapOf<KParameter, Any?>()
                for (binding in bindings) {
                    args[binding.property.kProp] = convert(values[binding.valueIndex], binding)
                }
                if (missing.isNotEmpty()) {
                    throw KapperMappingException(mappingFailureMessage(missing, fields))
                }
                reflectionData.constructor.callBy(args)
            }
        }
    }

    private fun convert(
        value: Any?,
        binding: ColumnBinding<T>,
    ): Any? {
        val property = binding.property
        return when {
            value == null -> null
            // List element types must be checked separately because of type erasure.
            property.listElementType != null && value is List<*> -> coerceListElements(value, property.listElementType)
            !property.javaType.isInstance(value) -> typesConverter.convert(value, property.type.java, binding.context)
            else -> value
        }
    }

    private fun coerceListElements(
        value: List<*>,
        elementType: KClass<*>,
    ): List<*> {
        // Fast path: when every element already matches the declared element type, keep the
        // original list, preserving its concrete type (e.g. MutableList) rather than always
        // rebuilding it as an ArrayList.
        if (value.all { it == null || elementType.isInstance(it) }) return value
        return value.map { element ->
            when {
                element == null -> null
                elementType.isInstance(element) -> element
                else -> typesConverter.convert(element, elementType.java)
            }
        }
    }

    private fun mappingFailureMessage(
        missing: List<String>,
        fields: Map<String, Field>,
    ): String =
        buildString {
            append("Cannot map to ${clazz.name}: ")
            append("the following non-optional constructor parameters are missing: $missing. ")
            append("Columns returned: ${describeColumns(fields)}. ")
            append("Expected constructor parameters: ${reflectionData.constructor.parameters.mapNotNull { it.name }}. ")
            append("Hint: alias the columns (e.g. SELECT full_name AS name), or register a custom mapper.")
        }

    override fun createInstance(
        resultSet: ResultSet,
        fields: Map<String, Field>,
    ): T = bind(fields)(resultSet)

    override fun invoke(
        resultSet: ResultSet,
        fields: Map<String, Field>,
    ): T = createInstance(resultSet, fields)
}
