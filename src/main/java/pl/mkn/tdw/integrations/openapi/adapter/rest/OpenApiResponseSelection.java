package pl.mkn.tdw.integrations.openapi.adapter.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import pl.mkn.tdw.integrations.openapi.contract.OpenApiResult;

final class OpenApiResponseSelection {
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final String HTTP_NOTE = "Odpowiedź HTTP nie potwierdza wszystkich skutków biznesowych.";

    private OpenApiResponseSelection() {}

    static OpenApiResult select(int status, JsonNode body, JsonNode arguments, boolean jsonBody, boolean textBody) {
        int limit = arguments.path("responseTailChars").asInt(Integer.MAX_VALUE);
        if (arguments.has("responsePointers")) {
            if (!jsonBody)
                return result(status, JSON.nullNode(), "Odpowiedź nie zawiera JSON do wyboru przez responsePointers.");
            var matches = JSON.arrayNode();
            for (var pointer : arguments.get("responsePointers")) {
                var match = matches.addObject().put("pointer", pointer.textValue());
                var value = body.at(pointer.textValue());
                match.put("found", !value.isMissingNode());
                if (!value.isMissingNode()) match.set("value", tail(value, limit, match));
            }
            return result(status, matches, "");
        }
        if (!body.isTextual() || !(textBody || jsonBody))
            return result(status, JSON.nullNode(), jsonBody
                    ? "Wskaż pola tekstowe przez responsePointers."
                    : "Odpowiedź nie zawiera tekstu do skrócenia.");
        var metadata = JSON.objectNode();
        var selected = tail(body, limit, metadata);
        return result(status, selected, metadata.has("originalLength")
                ? "Zwrócono ostatnie " + limit + " z " + metadata.get("originalLength") + " znaków." : "");
    }

    private static JsonNode tail(JsonNode value, int limit, ObjectNode metadata) {
        if (!value.isTextual() || value.textValue().length() <= limit) return value;
        var text = value.textValue();
        int length = text.codePointCount(0, text.length());
        if (length <= limit) return value;
        metadata.put("originalLength", length);
        return JSON.textNode(text.substring(text.offsetByCodePoints(text.length(), -limit)));
    }

    private static OpenApiResult result(int status, JsonNode body, String detail) {
        return new OpenApiResult("RESPONSE_RECEIVED", status, body, (detail + " " + HTTP_NOTE).strip());
    }
}
