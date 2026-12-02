package pl.mkn.tdw.agenttools.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Model-facing projection of an inline tool input schema. Identical sub-schemas that repeat
 * (typically across product variants) are emitted once under {@code $defs} and referenced by
 * {@code #/$defs/dN}. The validation schema and the operator-facing schema stay fully inline.
 */
public final class OpenApiToolSchema {
    static final int MIN_SHARED_CHARACTERS = 120;
    private static final Set<String> SINGLE = Set.of("items", "additionalProperties", "not");
    private static final Set<String> COMPOSITIONS = Set.of("allOf", "oneOf", "anyOf");

    private final Map<String, Integer> occurrences = new HashMap<>();
    private final Map<String, String> names = new HashMap<>();
    private final ObjectNode definitions = JsonNodeFactory.instance.objectNode();

    private OpenApiToolSchema() {
    }

    public static JsonNode compact(JsonNode schema) {
        if (!schema.isObject() || schema.has("$defs")) return schema;
        var projection = new OpenApiToolSchema();
        projection.count(schema);
        if (projection.occurrences.values().stream().noneMatch(count -> count > 1)) return schema;
        var result = projection.body((ObjectNode) schema);
        if (!projection.definitions.isEmpty()) result.set("$defs", projection.definitions);
        return result;
    }

    private void count(JsonNode node) {
        if (!node.isObject()) return;
        var key = node.toString();
        if (key.length() >= MIN_SHARED_CHARACTERS && occurrences.merge(key, 1, Integer::sum) > 1) return;
        children(node).forEach(this::count);
    }

    private JsonNode share(JsonNode node) {
        if (!node.isObject()) return node.deepCopy();
        var key = node.toString();
        if (key.length() < MIN_SHARED_CHARACTERS || occurrences.getOrDefault(key, 0) < 2) return body((ObjectNode) node);
        var name = names.get(key);
        if (name == null) {
            name = "d" + (names.size() + 1);
            names.put(key, name);
            definitions.set(name, body((ObjectNode) node));
        }
        return JsonNodeFactory.instance.objectNode().put("$ref", "#/$defs/" + name);
    }

    private ObjectNode body(ObjectNode node) {
        var copy = JsonNodeFactory.instance.objectNode();
        node.fields().forEachRemaining(entry -> {
            var key = entry.getKey();
            var value = entry.getValue();
            if (key.equals("properties") && value.isObject()) {
                var properties = copy.putObject(key);
                value.fields().forEachRemaining(property -> properties.set(property.getKey(), share(property.getValue())));
            } else if (SINGLE.contains(key) && value.isObject()) {
                copy.set(key, share(value));
            } else if (COMPOSITIONS.contains(key) && value.isArray()) {
                var array = copy.putArray(key);
                value.forEach(child -> array.add(share(child)));
            } else {
                copy.set(key, value.deepCopy());
            }
        });
        return copy;
    }

    private static List<JsonNode> children(JsonNode node) {
        var result = new ArrayList<JsonNode>();
        var properties = node.path("properties");
        if (properties.isObject()) properties.elements().forEachRemaining(result::add);
        SINGLE.forEach(key -> {
            if (node.path(key).isObject()) result.add(node.get(key));
        });
        COMPOSITIONS.forEach(key -> {
            if (node.path(key).isArray()) node.get(key).forEach(result::add);
        });
        return result;
    }
}
