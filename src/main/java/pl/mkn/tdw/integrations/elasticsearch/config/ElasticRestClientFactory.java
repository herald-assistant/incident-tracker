package pl.mkn.tdw.integrations.elasticsearch.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import pl.mkn.tdw.integrations.elasticsearch.internal.ElasticConnectionDetails;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

@Component
@Slf4j
public class ElasticRestClientFactory {

    private static final TrustManager[] TRUST_ALL_MANAGERS = new TrustManager[]{
            new X509TrustManager() {
                @Override
                public void checkClientTrusted(X509Certificate[] chain, String authType) {
                }

                @Override
                public void checkServerTrusted(X509Certificate[] chain, String authType) {
                }

                @Override
                public X509Certificate[] getAcceptedIssuers() {
                    return new X509Certificate[0];
                }
            }
    };

    private final RestClient.Builder restClientBuilder;
    private final ClientHttpRequestFactory requestFactory;

    @Autowired
    public ElasticRestClientFactory(RestClient.Builder restClientBuilder) {
        this(restClientBuilder, insecureRequestFactory(false));
        log.warn("Elasticsearch REST client is configured to ignore SSL certificate and hostname validation errors. Use only in trusted internal environments.");
    }

    ElasticRestClientFactory(RestClient.Builder restClientBuilder, ClientHttpRequestFactory requestFactory) {
        this.restClientBuilder = restClientBuilder;
        this.requestFactory = requestFactory;
    }

    private static final class DomainTransport {
        static final ClientHttpRequestFactory INSTANCE = insecureRequestFactory(true);
    }

    static ElasticRestClientFactory forMockServer(RestClient.Builder restClientBuilder) {
        return new ElasticRestClientFactory(restClientBuilder, null);
    }

    public RestClient create(ElasticConnectionDetails connectionDetails) {
        var builder = restClientBuilder.clone()
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("kbn-xsrf", "true")
                .defaultHeader("x-elastic-internal-origin", "Kibana");

        if (connectionDetails.domainMethod() != null) {
            connectionDetails.domainMethod().configure(builder, HttpHeaders.AUTHORIZATION, "Bearer ");
        } else if (StringUtils.hasText(connectionDetails.authorizationHeader())) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, connectionDetails.authorizationHeader());
        }

        if (requestFactory != null) {
            builder.requestFactory(connectionDetails.domainMethod() == null ? requestFactory : DomainTransport.INSTANCE);
        }

        return builder.build();
    }

    private static ClientHttpRequestFactory insecureRequestFactory(boolean domain) {
        var sslContext = insecureSslContext();

        return new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
                super.prepareConnection(connection, httpMethod);
                if (domain) connection.setInstanceFollowRedirects(false);

                if (connection instanceof HttpsURLConnection httpsConnection) {
                    httpsConnection.setSSLSocketFactory(sslContext.getSocketFactory());
                    httpsConnection.setHostnameVerifier((hostname, session) -> true);
                }
            }
        };
    }

    private static SSLContext insecureSslContext() {
        try {
            var sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, TRUST_ALL_MANAGERS, new SecureRandom());
            return sslContext;
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to create insecure SSL context for Elasticsearch REST client.", exception);
        }
    }

}
