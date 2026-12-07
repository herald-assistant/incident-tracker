package pl.mkn.tdw.integrations.httpauth.contract;

import java.net.URI;
import java.util.function.Function;
import org.springframework.web.client.RestClient;

/** A backend-only binding to the installation's trusted API origin. */
public record DomainMethod(String fileName, String baseUrl, Function<URI, String> token) {
    public void configure(RestClient.Builder builder, String header, String prefix) {
        builder.requestInterceptor((request, body, execution) -> {
            URI target = request.getURI();
            if (baseUrl == null || !HttpAuthProfile.endpoint(baseUrl).resolve("/").equals(target.resolve("/")))
                throw new HttpAuthException("Adres API metody domenowej musi odpowiadać base-url instalacji.");
            request.getHeaders().set(header, prefix + token.apply(target));
            return execution.execute(request, body);
        });
    }
}
