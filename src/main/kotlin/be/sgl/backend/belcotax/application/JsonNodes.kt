package be.sgl.backend.belcotax.application

import tools.jackson.databind.JsonNode

internal fun JsonNode.text(name: String): String? = get(name)?.takeIf { it.isValueNode && !it.isNull }?.asString()
