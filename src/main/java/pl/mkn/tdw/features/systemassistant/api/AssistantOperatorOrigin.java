package pl.mkn.tdw.features.systemassistant.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.net.URI;

final class AssistantOperatorOrigin {
    private AssistantOperatorOrigin() {}

    static void check(HttpServletRequest request) {
        String header = request.getHeader("Origin");
        if ("cross-site".equals(request.getHeader("Sec-Fetch-Site"))) throw forbidden();
        if (header == null) return;
        try {
            var origin = URI.create(header);
            var target = URI.create(request.getRequestURL().toString());
            if (origin.getHost() == null || origin.getUserInfo() != null || !origin.getPath().isEmpty()
                    || origin.getQuery() != null || origin.getFragment() != null
                    || !target.getScheme().equalsIgnoreCase(origin.getScheme())
                    || !origin.getHost().equalsIgnoreCase(target.getHost()) || port(origin) != port(target))
                throw forbidden();
        } catch (IllegalArgumentException malformed) {
            throw forbidden();
        }
    }

    private static int port(URI uri) {
        if (uri.getPort() >= 0) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Niedozwolone źródło żądania operatora.");
    }
}
