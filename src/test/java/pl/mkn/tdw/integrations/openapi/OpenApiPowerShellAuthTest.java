package pl.mkn.tdw.integrations.openapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.*;
import org.springframework.web.client.RestClient;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import pl.mkn.tdw.integrations.httpauth.service.HttpAuthenticationService;
import pl.mkn.tdw.integrations.openapi.adapter.rest.OpenApiRestExecutor;
import pl.mkn.tdw.integrations.openapi.contract.*;
import pl.mkn.tdw.testsupport.integrations.IntegrationRestClientBuilderFactoryTestCreator;
import java.net.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.assertj.core.api.Assertions.*;

@EnabledOnOs(OS.WINDOWS)
class OpenApiPowerShellAuthTest {
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path workspace;

    @Test void sendsProviderTokenInIndependentRequestAndStopsOnFailure() throws Exception {
        var received = new CopyOnWriteArrayList<String>();
        var first = receiver("first", received);
        var second = receiver("second", received);
        try {
            var mapper = new ObjectMapper();
            var authService = new HttpAuthenticationService(null, null, new pl.mkn.tdw.integrations.httpauth.adapter.script.DomainScripts(workspace));
            var executor = new OpenApiRestExecutor(IntegrationRestClientBuilderFactoryTestCreator.create(RestClient.builder()), mapper, authService);
            var args = new OpenApiArguments(mapper.createObjectNode());
            var one = profile("'{\"token\":\"fixture-one\"}'");
            var two = profile("'{\"token\":\"fixture-two\"}'");
            for (int status : List.of(200, 401, 403)) {
                var server = status == 401 ? second : first;
                var auth = status == 401 ? two : one;
                assertThat(executor.execute(new OpenApiExecution(operation(mapper, server, status), auth), args).statusCode()).isEqualTo(status);
            }
            var failure = executor.execute(new OpenApiExecution(operation(mapper, first, 200), profile("throw 'fixture-secret'")), args);
            assertThat(failure.outcome()).isEqualTo("AUTH_REQUIRED");
            assertThat(failure.toString()).doesNotContain("fixture-secret");
            assertThat(received).containsExactly("first Bearer fixture-one", "second Bearer fixture-two", "first Bearer fixture-one");
        } finally { first.stop(0); second.stop(0); }
    }

    @Test void refreshesEditedScriptAndRejectsRemovalBeforeCacheHit() throws Exception {
        var catalog = new pl.mkn.tdw.integrations.httpauth.adapter.script.DomainScripts(workspace);
        var auth = new HttpAuthenticationService(null, null, catalog);
        var profile = profile("'{\"token\":\"before\",\"expiresAt\":\"2099-01-01T00:00:00Z\"}'");
        var target = URI.create("https://example.invalid");
        assertThat(auth.authorization(profile, target)).isEqualTo("Bearer before");
        var path = workspace.resolve("system-assistant/domain-scripts").resolve(profile.scriptFileName());
        java.nio.file.Files.writeString(path, "'{\"token\":\"after\",\"expiresAt\":\"2099-01-01T00:00:00Z\"}'");
        assertThat(auth.authorization(profile, target)).isEqualTo("Bearer after");
        java.nio.file.Files.delete(path);
        assertThatThrownBy(() -> auth.authorization(profile, target)).hasMessageContaining(profile.scriptFileName().replace(".ps1", "")).hasMessageNotContaining(".ps1");
    }

    private HttpServer receiver(String name, List<String> received) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                received.add(name + " " + exchange.getRequestHeaders().getFirst("Authorization"));
                exchange.sendResponseHeaders(Integer.parseInt(exchange.getRequestURI().getPath().substring(1)), -1);
            }
        });
        server.start();
        return server;
    }

    private OpenApiOperation operation(ObjectMapper mapper, HttpServer server, int status) throws Exception {
        var schema = mapper.readTree("{\"type\":\"object\"}");
        return new OpenApiOperation("oa_fixture_myself", "Myself", "GET",
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()), "/" + status, List.of(),
                schema, schema, "READ_ONLY", Map.of(), (code, mime, body) -> mapper.missingNode(), null, null);
    }

    private HttpAuthProfile profile(String script) throws Exception {
        var file = java.nio.file.Files.createTempFile(workspace.resolve("system-assistant/domain-scripts"), "fixture", ".ps1");
        java.nio.file.Files.writeString(file, script);
        return new HttpAuthProfile("fixture", "Fixture", "SCRIPT", null, null, null,
                null, null, null, null, null, null, null, file.getFileName().toString());
    }
}
