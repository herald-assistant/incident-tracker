package pl.mkn.tdw.integrations.httpauth.contract;

import java.net.URI;
import java.util.function.Function;
import org.springframework.web.client.RestClient;

/** A backend-only binding to the installation's trusted API origin. */
public record DomainMethod(String fileName, String baseUrl, Function<URI, HttpCredential> credential) {
    public void configure(RestClient.Builder builder, String header, String prefix) {
        builder.requestInterceptor((request, body, execution) -> {
            URI target = request.getURI();
            if (baseUrl == null || !HttpAuthProfile.endpoint(baseUrl).resolve("/").equals(target.resolve("/")))
                throw new HttpAuthException("Adres API metody domenowej musi odpowiadać base-url instalacji.");
            credential.apply(target).applyTo(request.getHeaders(), header, prefix);
            return execution.execute(request, body);
        });
    }
}
