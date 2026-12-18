package com.mercateo.jsonschema.generictype

import java.lang.reflect.ParameterizedType
import java.util.Map

internal class GenericParameterizedType<T>(type: ParameterizedType, rawType: Class<T>) :
    GenericTypeAbstract<T, ParameterizedType>(rawType, type) {

    override val simpleName: String
        get() = type.typeName

    override val name: String
        get() = type.typeName

    override val containedType: GenericType<*>
        get() {
            val actualTypeArguments = type.actualTypeArguments
            if (actualTypeArguments.size > 1) {
                if (Map::class.java.isAssignableFrom(rawType)) {
                    // for maps the contained type is the value type
                    return GenericType.of<Any>(actualTypeArguments[1], null)
                }
                throw IllegalStateException("$type not supported for subtyping")
            }
            return GenericType.of(actualTypeArguments[0], rawType)
        }

    override fun toString(): String {
        return type.toString()
    }
}
