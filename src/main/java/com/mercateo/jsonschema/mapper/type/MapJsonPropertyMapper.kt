package com.mercateo.jsonschema.mapper.type

import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.databind.node.ObjectNode
import com.mercateo.jsonschema.mapper.ObjectContext
import com.mercateo.jsonschema.mapper.SchemaPropertyMapper

internal class MapJsonPropertyMapper(
    private val schemaPropertyMapper: SchemaPropertyMapper,
    private val nodeFactory: JsonNodeFactory
) : JsonPropertyMapper {

    override fun toJson(property: ObjectContext<*>): ObjectNode {
        val propertyNode = ObjectNode(nodeFactory)
        propertyNode.put("type", "object")
        if (property.property.children.isNotEmpty()) {
            propertyNode.set<ObjectNode>(
                "additionalProperties",
                schemaPropertyMapper.toJson(ObjectContext(property.property.children[0]))
            )
        }
        return propertyNode
    }
}
