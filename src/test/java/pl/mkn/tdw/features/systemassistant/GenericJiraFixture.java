package pl.mkn.tdw.features.systemassistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Runs the published example contract against two local CRM responses. */
final class GenericJiraFixture implements AutoCloseable {
    private final HttpServer server;
    private final String method;
    final String issueMarker = "CRM-" + UUID.randomUUID();
    final String listMarker = "CRM-" + UUID.randomUUID();
    final JsonNode issue;
    final JsonNode projects;

    GenericJiraFixture(ObjectMapper mapper, String method) throws IOException {
        this.method = method;
        var object = mapper.createObjectNode();
        object.putObject("fields").putArray("customValues").addObject().put("marker", issueMarker);
        issue = object;
        var array = mapper.createArrayNode();
        array.addNull().add(7).addArray().addObject().put("marker", listMarker);
        projects = array;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serve("/rest/api/3/issue/CRM-1", mapper.writeValueAsBytes(issue));
        serve("/rest/api/3/project", mapper.writeValueAsBytes(projects));
        server.start();
    }

    private void serve(String path, byte[] bytes) {
        server.createContext(path, exchange -> {
            try (exchange) {
                if (!method.equalsIgnoreCase(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(405, -1);
                    return;
                }
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(method.equals("Post") ? 201 : 200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
    }

    String contract() throws IOException {
        return Files.readString(Path.of("docs/examples/system-assistant/jira-generic-http.yaml"))
                .replace("https://example.atlassian.net", "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @Override public void close() { server.stop(0); }
}
