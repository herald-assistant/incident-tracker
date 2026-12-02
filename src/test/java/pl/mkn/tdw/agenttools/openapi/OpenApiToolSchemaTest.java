package pl.mkn.tdw.agenttools.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiToolSchemaTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String FEE = """
            {"type":"object","description":"Opłata za obsługę klienta CRM, wspólna dla wielu wariantów zgłoszenia",
             "properties":{"kind":{"type":"string","enum":["STANDARD","PREMIUM"]},"percentage":{"type":"number","minimum":0}},
             "required":["kind"]}""";

    @Test
    void sharesRepeatedSubSchemasAndKeepsTheSameMeaning() throws Exception {
        var schema = MAPPER.readTree("""
                {"type":"object","properties":{"body":{"oneOf":[
                  {"type":"object","properties":{"type":{"enum":["A"]},"fees":{"type":"array","items":%1$s}}},
                  {"type":"object","properties":{"type":{"enum":["B"]},"fees":{"type":"array","items":%1$s},"note":{"type":"string"}}}
                ]}}}""".formatted(FEE));

        var compact = OpenApiToolSchema.compact(schema);

        assertThat(compact.toString()).hasSizeLessThan(schema.toString().length());
        assertThat(compact.path("$defs").size()).isPositive();
        assertThat(compact.toString()).contains("#/$defs/");
        assertThat(inline(compact, compact.path("$defs"))).isEqualTo(schema);
    }

    @Test
    void leavesSchemasWithoutRepeatedPartsUntouched() throws Exception {
        var schema = MAPPER.readTree("{\"type\":\"object\",\"properties\":{\"id\":{\"type\":\"integer\"},\"fee\":" + FEE + "}}");

        assertThat(OpenApiToolSchema.compact(schema)).isEqualTo(schema);
    }

    @Test
    void doesNotReshapeAnythingOutsideSchemaPositions() throws Exception {
        var schema = MAPPER.readTree("""
                {"type":"object","default":%1$s,"properties":{"a":%1$s,"b":%1$s,"c":{"enum":[%1$s,%1$s]}}}""".formatted(FEE));

        var compact = OpenApiToolSchema.compact(schema);

        assertThat(compact.path("default")).isEqualTo(schema.path("default"));
        assertThat(compact.path("properties").path("c")).isEqualTo(schema.path("properties").path("c"));
        assertThat(inline(compact, compact.path("$defs"))).isEqualTo(schema);
    }

    private static JsonNode inline(JsonNode node, JsonNode definitions) {
        if (node.isObject() && node.has("$ref")) {
            return inline(definitions.get(node.get("$ref").asText().substring("#/$defs/".length())), definitions);
        }
        if (node.isObject()) {
            var result = MAPPER.createObjectNode();
            node.fields().forEachRemaining(entry -> {
                if (!entry.getKey().equals("$defs")) result.set(entry.getKey(), inline(entry.getValue(), definitions));
            });
            return result;
        }
        if (node.isArray()) {
            ArrayNode result = MAPPER.createArrayNode();
            node.forEach(child -> result.add(inline(child, definitions)));
            return result;
        }
        return node;
    }
}
