package pl.mkn.tdw.features.systemassistant.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import pl.mkn.tdw.features.systemassistant.config.SystemAssistantConfigurationService;
import pl.mkn.tdw.integrations.httpauth.ScriptAuthTestPort;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;
import java.time.Instant;

@RestController
@RequestMapping("/api/system-assistant/auth")
@ConditionalOnProperty(name = "system-assistant.enabled", havingValue = "true")
@lombok.RequiredArgsConstructor
public class SystemAssistantScriptTestController {
    private final SystemAssistantConfigurationService configuration;
    private final ScriptAuthTestPort scripts;
    @GetMapping("/scripts")
    public ResponseEntity<java.util.List<String>> files() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(scripts.scriptFiles());
    }

    public record Result(boolean success, Instant expiresAt) {}

    @PostMapping(value = "/{id}/test", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Result> test(@PathVariable String id, HttpServletRequest request) {
        AssistantOperatorOrigin.check(request);
        var saved = configuration.current().authProfiles().stream()
                .filter(p -> p.id().equals(id) && "SCRIPT".equals(p.type())).findFirst()
                .orElseThrow(() -> new HttpAuthException("Wybierz zapisany profil uwierzytelniania domenowego."));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Result(true, scripts.testScript(saved)));
    }
}
