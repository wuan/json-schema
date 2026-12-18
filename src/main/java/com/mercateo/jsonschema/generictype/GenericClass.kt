package com.mercateo.jsonschema.generictype

import com.googlecode.gentyref.GenericTypeReflector

internal class GenericClass<T>(type: Class<T>) : GenericTypeAbstract<T, Class<*>>(type, type) {

    override val containedType: GenericType<*>
        get() {
            if (rawType.isArray) {
                return GenericType.of(
                    GenericTypeReflector.getArrayComponentType(rawType),
                    rawType.componentType
                )
            }
            if (Iterable::class.java.isAssignableFrom(rawType) || Map::class.java.isAssignableFrom(rawType)) {
                // raw collection or map without type information: element/value type is unconstrained
                return GenericType.of(Any::class.java)
            }
            throw IllegalStateException("GenericClass $simpleName has no contained type")
        }

    override val isIterable: Boolean
        get() = rawType.isArray || Iterable::class.java.isAssignableFrom(rawType)

    override fun toString(): String {
        return rawType.toString()
    }
}
