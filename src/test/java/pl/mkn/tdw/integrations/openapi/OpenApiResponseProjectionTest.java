package pl.mkn.tdw.integrations.openapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import pl.mkn.tdw.integrations.openapi.service.OpenApiImporter;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiResponseProjectionTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final String contract = """
            openapi: 3.1.0
            info: {title: CRM, version: '1'}
            servers: [{url: 'https://crm.example.com'}]
            paths:
              /ticket:
                get:
                  operationId: readTicket
                  responses:
                    '200':
                      description: Ticket
                      content:
                        application/json: {schema: {$ref: '#/components/schemas/Ticket'}}
                        '*/*': {schema: {type: string}}
                    '201': {description: No content declared}
                    '202': {description: No schema, content: {'*/*': {}}}
                    default: {description: State, content: {'*/*': {schema: {type: boolean}}}}
            components:
              schemas:
                Ticket:
                  allOf:
                    - {type: object, properties: {id: {type: integer}}}
                    - type: object
                      properties:
                        note: {type: [string, 'null']}
                        children: {type: array, items: {$ref: '#/components/schemas/Ticket'}}
                        contact:
                          oneOf:
                            - {$ref: '#/components/schemas/Email'}
                            - {required: [phone], properties: {phone: {type: string}}}
                        tags:
                          anyOf:
                            - {required: [a], properties: {a: {type: string}}}
                            - {required: [b], properties: {b: {type: string}}}
                Email: {required: [email], properties: {email: {type: string}}}
            """;

    @Test void opensOnlyExplicitObjectsAndKeepsFilteringDeclaredChildren() throws Exception {
        var body = mapper.readTree("""
                {"extra":{"nested":[null,2]},"contact":{"email":"CRM","internal":"omitted"}}
                """);
        for (String setting : new String[]{"true", "false", "{}"}) {
            var yaml = contract.replace("Ticket:\n      allOf:", "Ticket:\n      additionalProperties: " + setting + "\n      allOf:");
            var projection = new OpenApiImporter(mapper).parse("crm", yaml).get(0).responseProjection();
            var result = projection.project(200, "application/json", body);
            assertThat(result.has("extra")).isEqualTo(setting.equals("true"));
            if (result.has("extra")) assertThat(result.get("extra")).isEqualTo(body.get("extra"));
            assertThat(result.get("contact")).isEqualTo(mapper.readTree("{\"email\":\"CRM\"}"));
        }
    }

    @Test void projectsMapValuesBySchemaOfAdditionalProperties() throws Exception {
        var yaml = """
                openapi: 3.1.0
                info: {title: Example API, version: '1'}
                servers: [{url: 'https://api.example.org'}]
                paths:
                  /entries:
                    get:
                      operationId: readEntries
                      responses:
                        '200':
                          description: Entries
                          content:
                            application/json:
                              schema:
                                type: object
                                additionalProperties: {$ref: '#/components/schemas/Entry'}
                components:
                  schemas:
                    Entry:
                      type: object
                      properties:
                        values: {type: array, items: {type: string}}
                        nested: {type: object, properties: {included: {type: string}}}
                """;
        var projection = new OpenApiImporter(mapper).parse("example", yaml).get(0).responseProjection();
        var body = mapper.readTree("""
                {"entry@key=A":{"values":["1"],"internal":"x","nested":{"included":"1","excluded":"9"}},"broken":"text","empty":{}}
                """);
        assertThat(projection.project(200, "application/json", body)).isEqualTo(mapper.readTree("""
                {"entry@key=A":{"values":["1"],"nested":{"included":"1"}},"empty":{}}
                """));
    }

    @Test void closedMapsAndReferencesToEmptySchemasOmitDynamicKeys() throws Exception {
        var yaml = """
                openapi: 3.1.0
                info: {title: Example API, version: '1'}
                servers: [{url: 'https://api.example.org'}]
                paths:
                  /entries:
                    get:
                      operationId: readEntries
                      responses:
                        '200':
                          description: Entries
                          content:
                            application/json:
                              schema:
                                type: object
                                properties:
                                  closed:
                                    allOf:
                                      - {additionalProperties: false}
                                      - {additionalProperties: {type: string}}
                                  empty: {additionalProperties: {$ref: '#/components/schemas/Empty'}}
                components:
                  schemas:
                    Empty: {}
                """;
        var projection = new OpenApiImporter(mapper).parse("example", yaml).get(0).responseProjection();
        var body = mapper.readTree("""
                {"closed":{"key":"value"},"empty":{"key":"value"}}
                """);
        assertThat(projection.project(200, "application/json", body))
                .isEqualTo(mapper.readTree("{\"closed\":{},\"empty\":{}}"));
    }

    @Test void followsRecursiveRefsAndProjectsMatchingVariantsAndNullableFields() throws Exception {
        var projection = new OpenApiImporter(mapper).parse("crm", contract).get(0).responseProjection();
        var body = mapper.readTree("""
                {"id":5,"note":null,"private":true,"children":[{"id":"wrong type","note":"Hi","private":17}],
                 "contact":{"email":"CRM","internal":"data"},"tags":{"a":"A","b":"B","other":"C"}}
                """);
        assertThat(projection.project(200, "application/json", body)).isEqualTo(mapper.readTree("""
                {"id":5,"note":null,"children":[{"note":"Hi"}],"contact":{"email":"CRM"},"tags":{"a":"A","b":"B"}}
                """));
        body.withObject("contact").put("phone", "CRM");
        assertThat(projection.project(200, "application/json", body).has("contact")).isFalse();
    }

    @Test void exactStatusAndExactMediaTakePrecedenceEvenWhenNoSchemaIsAvailable() throws Exception {
        var projection = new OpenApiImporter(mapper).parse("crm", contract).get(0).responseProjection();
        var value = mapper.readTree("true");
        for (int status : new int[]{201, 202}) assertThat(projection.project(status, "application/json", value).isMissingNode()).isTrue();
        assertThat(projection.project(399, "application/problem+json", value)).isEqualTo(value);
        assertThat(projection.project(200, "application/problem+json", value).isMissingNode()).isTrue();
    }
}
