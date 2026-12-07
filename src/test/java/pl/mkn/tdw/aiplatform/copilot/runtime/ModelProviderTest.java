package pl.mkn.tdw.aiplatform.copilot.runtime;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.mkn.tdw.aiplatform.copilot.runtime.options.OpenAiCompatibleModelCatalog;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;

class ModelProviderTest {
    @TempDir Path home;

    @Test
    void selectsResponsesForOpenAiAndRespectsExplicitProtocolForOtherEndpoints() {
        var provider = new ModelProviderProperties();
        provider.setMode(ModelProviderProperties.Mode.OPENAI_COMPATIBLE);
        provider.setApiKey("fixture-key");
        provider.setBaseUrl(URI.create("https://api.openai.com/v1/"));
        provider.validate();
        assertThat(provider.sdkProvider("gpt-5.6-terra", null).getWireApi()).isEqualTo("responses");
        provider.setWireApi(ModelProviderProperties.WireApi.COMPLETIONS);
        assertThat(provider.sdkProvider("model", null).getWireApi()).isEqualTo("completions");
        provider.setBaseUrl(URI.create("https://custom.example/v1"));
        provider.setWireApi(ModelProviderProperties.WireApi.AUTO);
        assertThat(provider.sdkProvider("model", null).getWireApi()).isEqualTo("completions");
        provider.setWireApi(ModelProviderProperties.WireApi.RESPONSES);
        assertThat(provider.sdkProvider("model", null).getWireApi()).isEqualTo("responses");
    }

    @Test
    void discoversModelsAndRoutesSelectedModelWithoutReturningCredentials() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var status = new AtomicInteger(200);
        var body = new AtomicReference<>("{\"data\":[{\"id\":\"a\"},{\"id\":\"b\"}]}");
        var header = new AtomicReference<String>();
        server.createContext("/v1/models", exchange -> {
            try (exchange) {
                header.set(exchange.getRequestHeaders().getFirst("Authorization"));
                var bytes = body.get().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status.get(), bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var sdk = new CopilotSdkProperties();
            sdk.setModelOptionsCacheTtl(Duration.ZERO);
            var config = sdk.modelProvider();
            config.setMode(ModelProviderProperties.Mode.OPENAI_COMPATIBLE);
            config.setBaseUrl(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/"));
            config.setApiKey("fixture-key");
            config.setModels(Map.of("b", new ModelProviderProperties.Capabilities(64000, 48000, true, List.of("high"))));
            config.validate();
            var catalog = new OpenAiCompatibleModelCatalog(config, sdk);
            var options = catalog.modelOptions(null);
            assertThat(options.models()).extracting("id").containsExactly("a", "b");
            assertThat(options.models().get(1).defaultPromptTokens()).isEqualTo(48000);
            assertThat(options.toString()).doesNotContain("fixture-key");
            assertThat(header.get()).isEqualTo("Bearer fixture-key");
            var provider = config.sdkProvider("b", "high");
            assertThat(provider.getWireModel()).isEqualTo("b");
            assertThat(provider.getMaxPromptTokens().orElseThrow()).isEqualTo(48000);
            assertThatThrownBy(() -> config.sdkProvider("b", "low")).isInstanceOf(IllegalArgumentException.class);
            body.set("{\"data\":[]}");
            assertThatThrownBy(() -> catalog.modelOptions(null)).hasMessageContaining("nie zwrócił");
            for (int failure : List.of(401, 403, 503)) {
                status.set(failure);
                assertThatThrownBy(() -> catalog.modelOptions(null)).hasMessageNotContaining("fixture-key");
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsUnavailableCatalogOnReadTimeout() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var release = new CountDownLatch(1);
        server.createContext("/models", exchange -> {
            try (exchange) {
                release.await();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        try {
            var sdk = new CopilotSdkProperties();
            sdk.setModelOptionsTimeout(Duration.ofMillis(200));
            var provider = sdk.modelProvider();
            provider.setBaseUrl(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
            provider.setApiKey("fixture-key");
            var catalog = new OpenAiCompatibleModelCatalog(provider, sdk);
            assertThatThrownBy(() -> catalog.modelOptions(null)).hasMessageContaining("Nie udało się pobrać modeli");
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    @Test
    void confirmsDestinationForResumeAndRetryAcrossRestartAndKeyRotation() {
        var sdk = new CopilotSdkProperties();
        sdk.setCopilotHome(home.toString());
        var config = sdk.modelProvider();
        config.setMode(ModelProviderProperties.Mode.OPENAI_COMPATIBLE);
        config.setBaseUrl(URI.create("https://a.example/v1"));
        config.setApiKey("first");
        ModelProviderSessionBinding.verify(sdk, "chat", false);
        config.setApiKey("rotated");
        ModelProviderSessionBinding.verify(sdk, "chat", true);
        config.setBaseUrl(URI.create("https://b.example/v1"));
        assertThatThrownBy(() -> ModelProviderSessionBinding.verify(sdk, "chat", true)).hasMessageContaining("dostawcę");
        assertThatThrownBy(() -> ModelProviderSessionBinding.verify(sdk, "chat", false)).hasMessageContaining("dostawcę");
        var copilot = new CopilotSdkProperties();
        copilot.setCopilotHome(home.toString());
        assertThatThrownBy(() -> ModelProviderSessionBinding.verify(copilot, "chat", true)).hasMessageContaining("dostawcę");
        assertThatThrownBy(() -> ModelProviderSessionBinding.verify(sdk, "copilot-chat", true)).hasMessageContaining("dostawcę");
        ModelProviderSessionBinding.verify(copilot, "copilot-chat", true);
    }
}
