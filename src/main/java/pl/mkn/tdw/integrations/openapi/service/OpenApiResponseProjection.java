package pl.mkn.tdw.integrations.openapi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.Schema;
import pl.mkn.tdw.integrations.openapi.contract.OpenApiOperation;

import java.util.*;

/** One projection per imported operation. All paths originate in the validated contract. */
final class OpenApiResponseProjection implements OpenApiOperation.ResponseProjection {
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final JsonNode OMITTED = MissingNode.getInstance();
    private final JsonNode responses;
    private final JsonNode components;
    private final Map<JsonNode, Schema> variants = Collections.synchronizedMap(new IdentityHashMap<>());

    OpenApiResponseProjection(JsonNode responses, JsonNode components) {
        this.responses = responses;
        this.components = components;
    }

    @Override
    public JsonNode project(int status, String mediaType, JsonNode body) {
        var response = responses.path(Integer.toString(status));
        if (response.isMissingNode()) response = responses.path("default");
        var content = response.path("content");
        var media = content.has(mediaType) ? content.get(mediaType) : content.path("*/*");
        if (!media.has("schema")) return OMITTED;
        return project(List.of(media.get("schema")), body);
    }

    private JsonNode project(List<JsonNode> schemas, JsonNode value) {
        var active = Collections.newSetFromMap(new IdentityHashMap<JsonNode, Boolean>());
        for (var schema : schemas) if (!collect(schema, value, active)) return OMITTED;
        if (value.isObject()) {
            var additional = active.stream().map(schema -> schema.get("additionalProperties"))
                    .filter(Objects::nonNull).map(this::resolveAlias).toList();
            boolean closed = additional.contains(BooleanNode.FALSE);
            boolean open = !closed && additional.contains(BooleanNode.TRUE);
            var mapValues = additional.stream().filter(schema -> schema.isObject() && !schema.isEmpty()).toList();
            var result = JSON.objectNode();
            value.fields().forEachRemaining(field -> {
                var declarations = active.stream().map(schema -> schema.path("properties").get(field.getKey()))
                        .filter(Objects::nonNull).toList();
                if (declarations.isEmpty() && !closed) declarations = mapValues;
                if (declarations.isEmpty()) {
                    if (open) result.set(field.getKey(), field.getValue());
                    return;
                }
                var projected = project(declarations, field.getValue());
                if (!projected.isMissingNode()) result.set(field.getKey(), projected);
            });
            return result;
        }
        if (value.isArray()) {
            var items = active.stream().map(schema -> schema.get("items")).filter(Objects::nonNull).toList();
            var result = JSON.arrayNode();
            if (!items.isEmpty()) for (var element : value) {
                var projected = project(items, element);
                if (!projected.isMissingNode()) result.add(projected);
            }
            return result;
        }
        return value;
    }

    private boolean collect(JsonNode schema, JsonNode value, Set<JsonNode> active) {
        if (!active.add(schema)) return true;
        if (schema.isBoolean()) return schema.booleanValue();
        if (schema.path("writeOnly").asBoolean() || !acceptsType(schema, value)) return false;
        if (schema.has("$ref") && !collect(target(schema.get("$ref").asText()), value, active)) return false;
        for (var child : schema.path("allOf")) if (!collect(child, value, active)) return false;
        for (var keyword : List.of("oneOf", "anyOf")) {
            if (!schema.has(keyword)) continue;
            var matches = new ArrayList<JsonNode>();
            for (var child : schema.get(keyword)) {
                if (variants.computeIfAbsent(child, this::compileVariant).validate(value).isEmpty()) matches.add(child);
            }
            if (matches.isEmpty() || keyword.equals("oneOf") && matches.size() != 1) return false;
            for (var match : matches) if (!collect(match, value, active)) return false;
        }
        return true;
    }

    private static boolean acceptsType(JsonNode schema, JsonNode value) {
        var type = schema.path("type");
        if (type.isMissingNode() || value.isNull() && schema.path("nullable").asBoolean()) return true;
        if (type.isArray()) {
            for (var option : type) if (matchesType(option.asText(), value)) return true;
            return false;
        }
        return matchesType(type.asText(), value);
    }

    private static boolean matchesType(String type, JsonNode value) {
        return switch (type) {
            case "object" -> value.isObject();
            case "array" -> value.isArray();
            case "string" -> value.isTextual();
            case "boolean" -> value.isBoolean();
            case "integer" -> value.isNumber() && value.decimalValue().stripTrailingZeros().scale() <= 0;
            case "number" -> value.isNumber();
            case "null" -> value.isNull();
            default -> false;
        };
    }

    private JsonNode target(String reference) {
        return components.at(reference.substring("#/components/schemas".length()));
    }

    private JsonNode resolveAlias(JsonNode schema) {
        while (schema.size() == 1 && schema.has("$ref")) schema = target(schema.get("$ref").asText());
        return schema;
    }

    private Schema compileVariant(JsonNode branch) {
        // Keep productive recursive references as references in the validator too.
        var definitions = JSON.objectNode();
        var names = new HashMap<String, String>();
        var schema = normalize(branch, definitions, names);
        if (schema instanceof ObjectNode object && !definitions.isEmpty()) object.set("$defs", definitions);
        return OpenApiSchema.compileResponseVariant(schema);
    }

    private JsonNode normalize(JsonNode schema, ObjectNode definitions, Map<String, String> names) {
        if (!schema.isObject()) return schema;
        ObjectNode result = schema.deepCopy();
        if (schema.has("$ref")) {
            String reference = schema.get("$ref").asText();
            String key = names.get(reference);
            if (key == null) {
                key = "schema" + names.size();
                names.put(reference, key);
                definitions.set(key, normalize(target(reference), definitions, names));
            }
            result.put("$ref", "#/$defs/" + key);
        }
        OpenApiSchema.normalizeValueConstraints(schema, result);
        schema.path("properties").fields().forEachRemaining(field ->
                result.withObject("properties").set(field.getKey(), normalize(field.getValue(), definitions, names)));
        for (var key : List.of("items", "additionalProperties")) {
            if (schema.has(key)) result.set(key, normalize(schema.get(key), definitions, names));
        }
        for (var key : List.of("allOf", "anyOf", "oneOf")) {
            if (schema.has(key)) {
                var children = result.putArray(key);
                schema.get(key).forEach(child -> children.add(normalize(child, definitions, names)));
            }
        }
        return result;
    }
}
