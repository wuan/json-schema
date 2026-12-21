package com.mercateo.jsonschema.mapper.type

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.BigIntegerNode
import com.fasterxml.jackson.databind.node.IntNode
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.databind.node.LongNode
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.databind.node.ShortNode
import com.mercateo.jsonschema.mapper.ObjectContext
import java.math.BigInteger
import javax.validation.constraints.Max
import javax.validation.constraints.Min

internal class IntegerJsonPropertyMapper(nodeFactory: JsonNodeFactory) : JsonPropertyMapper {

    private val primitiveJsonPropertyBuilder: PrimitiveJsonPropertyBuilder = PrimitiveJsonPropertyBuilder(nodeFactory)

    override fun toJson(property: ObjectContext<*>): ObjectNode {
        val nodeCreator: (Number) -> JsonNode = { value ->
            when (value) {
                is Int -> IntNode(value)
                is Long -> LongNode(value)
                is Short -> ShortNode(value)
                is Byte -> IntNode(value.toInt())
                is BigInteger -> BigIntegerNode(value)
                else -> throw IllegalStateException("cannot create Integer node for unknown type ${value.javaClass.name}")
            }
        }
        @Suppress("UNCHECKED_CAST") val propertyNode =
            primitiveJsonPropertyBuilder.forProperty(property as ObjectContext<Number>)
                .withType("integer").withDefaultAndAllowedValues(nodeCreator).build()

        property.property.annotations[Max::class.java]
            ?.fold(Long.MAX_VALUE) { max, ann -> if ((ann as Max).value < max) ann.value else max }
            ?.let { propertyNode.put("maximum", it) }

        property.property.annotations[Min::class.java]
            ?.fold(Long.MIN_VALUE) { min, ann -> if ((ann as Min).value > min) ann.value else min }
            ?.let { propertyNode.put("minimum", it) }

        return propertyNode
    }
}
