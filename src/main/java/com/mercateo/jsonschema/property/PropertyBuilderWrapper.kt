package com.mercateo.jsonschema.property

import com.mercateo.jsonschema.SchemaContext
import com.mercateo.jsonschema.SchemaGenerator
import com.mercateo.jsonschema.generictype.GenericType
import com.mercateo.jsonschema.mapper.PropertyChecker
import com.mercateo.jsonschema.property.mapper.PropertyMapper
import java.util.concurrent.ConcurrentHashMap

class PropertyBuilderWrapper(
    private val propertyBuilder: PropertyBuilder,
    private vararg val propertyMappers: PropertyMapper
) {

    // caches the fully mapped property tree per root type and property checker;
    // the tree depends only on these (the builder and mapper configuration is
    // fixed per wrapper instance), so sharing it across calls is safe
    private val knownProperties: ConcurrentHashMap<Pair<GenericType<*>, PropertyChecker>, Property<*, *>> =
        ConcurrentHashMap()

    fun <T> from(
        genericType: GenericType<T>,
        schemaContext: SchemaContext = SchemaContext(SchemaGenerator.defaultPropertyChecker)
    ): Property<Void, T> {
        @Suppress("UNCHECKED_CAST")
        return knownProperties.computeIfAbsent(Pair(genericType, schemaContext.propertyChecker)) {
            var property = propertyBuilder.from(genericType)

            for (propertyMapper in propertyMappers) {
                property = propertyMapper.from(property, schemaContext)
            }

            property
        } as Property<Void, T>
    }
}

fun <T> PropertyBuilderWrapper.from(clazz: Class<T>): Property<Void, T> {
    return from(GenericType.of(clazz))
}
