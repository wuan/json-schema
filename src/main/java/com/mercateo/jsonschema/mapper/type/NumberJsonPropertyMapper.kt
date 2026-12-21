package com.mercateo.jsonschema.mapper.type

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.BigIntegerNode
import com.fasterxml.jackson.databind.node.DecimalNode
import com.fasterxml.jackson.databind.node.DoubleNode
import com.fasterxml.jackson.databind.node.FloatNode
import com.fasterxml.jackson.databind.node.IntNode
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.databind.node.LongNode
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.databind.node.ShortNode
import com.mercateo.jsonschema.mapper.ObjectContext
import java.math.BigDecimal
import java.math.BigInteger

internal class NumberJsonPropertyMapper(nodeFactory: JsonNodeFactory) : JsonPropertyMapper {

    private val primitiveJsonPropertyBuilder: PrimitiveJsonPropertyBuilder = PrimitiveJsonPropertyBuilder(nodeFactory)

    override fun toJson(property: ObjectContext<*>): ObjectNode {
        @Suppress("UNCHECKED_CAST")
        return primitiveJsonPropertyBuilder.forProperty(property as ObjectContext<Number>) //
            .withType("number").withDefaultAndAllowedValues(this::createNode).build()
    }

    private fun createNode(value: Number): JsonNode {
        return when (value) {
            is Int -> IntNode(value)
            is Long -> LongNode(value)
            is Short -> ShortNode(value)
            is Byte -> IntNode(value.toInt())
            is Float -> FloatNode(value)
            is Double -> DoubleNode(value)
            is BigDecimal -> DecimalNode(value)
            is BigInteger -> BigIntegerNode(value)
            else -> throw IllegalStateException("cannot create Number node for unknown type ${value.javaClass.name}")
        }
    }
}
