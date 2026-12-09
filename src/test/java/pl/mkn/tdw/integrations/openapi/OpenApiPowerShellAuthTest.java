package pl.mkn.tdw.integrations.openapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.*;
import org.springframework.web.client.RestClient;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;
import pl.mkn.tdw.integrations.httpauth.adapter.script.DomainScripts;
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

    @Test void sendsHeadersFromExampleScriptWithoutCookieOrBearer() throws Exception {
        var received = new CopyOnWriteArrayList<Headers>();
        var api = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        api.createContext("/", exchange -> {
            try (exchange) {
                received.add(exchange.getRequestHeaders());
                exchange.sendResponseHeaders(204, -1);
            }
        });
        api.start();
        try {
            var mapper = new ObjectMapper();
            var auth = new HttpAuthenticationService(null, null, new DomainScripts(workspace));
            var executor = new OpenApiRestExecutor(IntegrationRestClientBuilderFactoryTestCreator.create(RestClient.builder()), mapper, auth);
            var operation = operation(mapper, api, 204);
            var arguments = new OpenApiArguments(mapper.createObjectNode());
            var result = executor.execute(new OpenApiExecution(operation, profileForFile("example.ps1")), arguments);
            assertThat(result.statusCode()).isEqualTo(204);
            assertThat(result.toString()).doesNotContain("crm-example-key", "crm-demo");
            assertThat(executor.execute(new OpenApiExecution(operation, null), arguments).statusCode()).isEqualTo(204);
            assertThat(received).hasSize(2);
            var scripted = received.get(0);
            assertThat(scripted.get("X-API-Key")).containsExactly("crm-example-key");
            assertThat(scripted.get("X-CRM-Tenant")).containsExactly("crm-demo");
            assertThat(scripted.getFirst("Cookie")).isNull();
            assertThat(scripted.getFirst("Authorization")).isNull();
            var anonymous = received.get(1);
            assertThat(anonymous.getFirst("X-API-Key")).isNull();
            assertThat(anonymous.getFirst("X-CRM-Tenant")).isNull();
        } finally { api.stop(0); }
    }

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
        var expiry = java.time.Instant.parse("2099-01-01T00:00:00Z");
        assertThat(auth.credential(profile, target)).isEqualTo(new HttpCredential.Token("before", expiry));
        var path = workspace.resolve("system-assistant/domain-scripts").resolve(profile.scriptFileName());
        java.nio.file.Files.writeString(path, "'{\"token\":\"after\",\"expiresAt\":\"2099-01-01T00:00:00Z\"}'");
        assertThat(auth.credential(profile, target)).isEqualTo(new HttpCredential.Token("after", expiry));
        java.nio.file.Files.delete(path);
        assertThatThrownBy(() -> auth.credential(profile, target)).hasMessageContaining(profile.scriptFileName().replace(".ps1", "")).hasMessageNotContaining(".ps1");
    }

    @Test void bindsSessionToOneOriginAndKeepsHeadersOutOfRedirectsAndUnrelatedRequests() throws Exception {
        var foreignRequests = new CopyOnWriteArrayList<String>();
        var foreign = receiver("foreign", foreignRequests);
        var api = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        record Received(String cookie, String csrf, String authorization) {}
        var seen = new CopyOnWriteArrayList<Received>();
        api.createContext("/", exchange -> {
            try (exchange) {
                var headers = exchange.getRequestHeaders();
                seen.add(new Received(headers.getFirst("Cookie"), headers.getFirst("X-CSRF-Token"), headers.getFirst("Authorization")));
                int status = Integer.parseInt(exchange.getRequestURI().getPath().substring(1));
                if (status == 302) exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + foreign.getAddress().getPort() + "/200");
                exchange.sendResponseHeaders(status, -1);
            }
        });
        api.start();
        try {
            var mapper = new ObjectMapper();
            var auth = new HttpAuthenticationService(null, null, new DomainScripts(workspace));
            var executor = new OpenApiRestExecutor(IntegrationRestClientBuilderFactoryTestCreator.create(RestClient.builder()), mapper, auth);
            var args = new OpenApiArguments(mapper.createObjectNode());
            var profile = profile("""
                    if ($env:TDW_AUTH_API_ORIGIN -notin @('local-test', 'http://127.0.0.1:%d')) { throw 'unrelated recipient' }
                    $session = if ($env:TDW_AUTH_API_ORIGIN -eq 'local-test') { 'local' } else { 'crm' }
                    @{ headers = @{ Cookie = "crm_session=$session"; 'X-CSRF-Token' = 'crm-check' }; expiresAt = '2099-01-01T00:00:00Z' } | ConvertTo-Json -Compress
                    """.formatted(api.getAddress().getPort()));
            assertThat(auth.testScript(profile)).isEqualTo(java.time.Instant.parse("2099-01-01T00:00:00Z"));
            for (int status : List.of(200, 302, 401)) {
                var result = executor.execute(new OpenApiExecution(operation(mapper, api, status), profile), args);
                assertThat(result.statusCode()).isEqualTo(status);
                assertThat(result.toString()).doesNotContain("crm_session", "crm-check");
            }
            var wrongOrigin = executor.execute(new OpenApiExecution(operation(mapper, foreign, 200), profile), args);
            assertThat(wrongOrigin.outcome()).isEqualTo("AUTH_REQUIRED");
            assertThat(foreignRequests).isEmpty();
            assertThat(executor.execute(new OpenApiExecution(operation(mapper, api, 200), null), args).statusCode()).isEqualTo(200);
            var session = new Received("crm_session=crm", "crm-check", null);
            assertThat(seen).containsExactly(session, session, session, new Received(null, null, null));
        } finally {
            api.stop(0);
            foreign.stop(0);
        }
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
        return profileForFile(file.getFileName().toString());
    }

    private HttpAuthProfile profileForFile(String fileName) {
        return new HttpAuthProfile("fixture", "Fixture", "SCRIPT", null, null, null,
                null, null, null, null, null, null, null, fileName);
    }
}
