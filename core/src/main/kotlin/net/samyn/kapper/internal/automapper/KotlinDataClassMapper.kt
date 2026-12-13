@file:JvmSynthetic

package net.samyn.kapper.internal.automapper

import net.samyn.kapper.Field
import net.samyn.kapper.KapperMappingException
import net.samyn.kapper.Mapper
import net.samyn.kapper.internal.AutoConverter
import net.samyn.kapper.internal.ColumnContext
import net.samyn.kapper.internal.autoConverter
import net.samyn.kapper.internal.convertMappedValue
import net.samyn.kapper.internal.rawClass
import java.lang.reflect.Type
import java.sql.ResultSet
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KParameter
import kotlin.reflect.KProperty1
import kotlin.reflect.KType
import kotlin.reflect.KTypeParameter
import kotlin.reflect.full.allSupertypes
import kotlin.reflect.full.declaredMemberProperties
import kotlin.reflect.full.isSubtypeOf
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.full.starProjectedType
import kotlin.reflect.jvm.isAccessible
import kotlin.reflect.jvm.javaType

private data class ReflectionData<T : Any>(
    val constructor: KFunction<T>,
    val properties: Map<String, PropertyData<T>>,
    val offsetTypes: Map<String, Class<*>>,
)

private data class PropertyData<T : Any>(
    val kProp: KParameter,
    val isOptional: Boolean,
    val type: KClass<T>,
    val javaType: Class<*> = type.java,
    val elementType: Type? = null,
    val containsInvalidListElement: ((Any?) -> Boolean)? = null,
)

/**
 * True if [type] is (or is a subtype of) [kotlin.collections.List].
 */
private fun KClass<*>.isList() = this == List::class || this.starProjectedType.run { isSubtypeOf(List::class.starProjectedType) }

private fun KType.listElementType(classifier: KClass<*>): KType? =
    if (arguments.isEmpty()) {
        classifier.allSupertypes.first { it.classifier == List::class }.arguments.single().type
    } else {
        arguments.first().type
    }

private fun KType.requiresNonNullElement(): Boolean =
    !isMarkedNullable &&
        when (val type = classifier) {
            is KTypeParameter -> type.upperBounds.any { it.requiresNonNullElement() }
            else -> true
        }

private fun KType.listNullCheck(valueClasses: Set<KClass<*>> = emptySet()): ((Any?) -> Boolean)? {
    val classifier = classifier as? KClass<*> ?: return null
    if (classifier.isList()) {
        val element = listElementType(classifier) ?: return null
        val rejectsNull = element.requiresNonNullElement()
        val nested = element.listNullCheck(valueClasses)
        if (!rejectsNull && nested == null) return null
        return { value ->
            value is List<*> &&
                value.any { elementValue ->
                    (elementValue == null && rejectsNull) || nested?.invoke(elementValue) == true
                }
        }
    }
    if (classifier == Optional::class) {
        val nested = arguments.single().type?.listNullCheck(valueClasses) ?: return null
        return { value -> nested((value as Optional<*>).orElse(null)) }
    }
    if (!classifier.isValue || classifier in valueClasses) return null
    val parameter = classifier.primaryConstructor!!.parameters.single()
    val nested = parameter.type.listNullCheck(valueClasses + classifier) ?: return null

    @Suppress("UNCHECKED_CAST")
    val property = classifier.declaredMemberProperties.single { it.name == parameter.name } as KProperty1<Any, *>
    property.isAccessible = true
    return { value -> value != null && nested(property.get(value)) }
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
                    val propertyType = p.type.classifier as KClass<T>
                    val listType = if (propertyType.isList()) p.type.listElementType(propertyType) else null
                    val elementType = if (propertyType == Optional::class) p.type.arguments.single().type else listType
                    p.name.normalisedColumnName() to
                        PropertyData(
                            p,
                            p.isOptional,
                            propertyType,
                            elementType = elementType?.javaType,
                            containsInvalidListElement = p.type.listNullCheck(),
                        )
                } as Map<String, PropertyData<Any>>
            val offsetTypes =
                properties.mapNotNull { (name, prop) ->
                    val target = if (prop.javaType == Optional::class.java) prop.elementType.rawClass() else prop.javaType
                    target?.takeIf { it in offsetTypes }?.let { name to it }
                }.toMap()
            ReflectionData(constructor, properties, offsetTypes)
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

        val reader = FieldsConverter(sqlConverter)
        val targets = columns.map { reflectionData.offsetTypes[it.key.normalisedColumnName()] }
        val allParametersBound = bindings.size == reflectionData.constructor.parameters.size
        return { resultSet ->
            val values = Array(columns.size) { reader.read(resultSet, columns[it].value, targets[it]) }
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
        val converted = typesConverter.convertMappedValue(value, property.javaType, binding.context, property.elementType)
        if (property.containsInvalidListElement?.invoke(converted) == true) {
            throw KapperMappingException("Column '${binding.context.label}' contains NULL for a non-null list element.")
        }
        return converted
    }

    internal fun validate(fields: Map<String, Field>) {
        validateUnmatchedColumns(fields, reflectionData.properties.keys)
        val returnedNames = fields.keys.mapTo(mutableSetOf()) { it.normalisedColumnName() }
        val required = reflectionData.properties.filter { (name, property) -> !property.isOptional && name !in returnedNames }
        if (required.isNotEmpty()) throw KapperMappingException(mappingFailureMessage(required.keys.toList(), fields))
        val defaulted = reflectionData.properties.filter { (name, property) -> property.isOptional && name !in returnedNames }
        if (defaulted.isNotEmpty()) {
            val names = defaulted.values.joinToString { it.kProp.name.orEmpty() }
            throw KapperMappingException("Missing result columns for defaulted constructor parameters: $names.")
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
