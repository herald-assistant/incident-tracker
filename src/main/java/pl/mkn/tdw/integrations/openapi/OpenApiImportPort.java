package pl.mkn.tdw.integrations.openapi;

import pl.mkn.tdw.integrations.openapi.contract.OpenApiOperation;
import java.util.List;

public interface OpenApiImportPort {
    List<OpenApiOperation> parse(String id, String yaml);

    /** May render a JSON object as block YAML for storage. Other documents retain their original text. */
    default String normalize(String document) {
        return document;
    }
}
