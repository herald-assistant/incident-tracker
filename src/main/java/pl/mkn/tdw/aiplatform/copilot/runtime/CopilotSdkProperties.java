package pl.mkn.tdw.aiplatform.copilot.runtime;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Getter
@Setter
@Slf4j
@Component
@ConfigurationProperties(prefix = "analysis.ai.copilot")
public class CopilotSdkProperties {

    public enum PermissionMode {
        APPROVE_ALL,
        DENY_ALL
    }

    @Getter(lombok.AccessLevel.NONE)
    @Setter(lombok.AccessLevel.NONE)
    private ModelProviderProperties modelProvider = new ModelProviderProperties();

    @org.springframework.beans.factory.annotation.Autowired
    void configureModelProvider(ModelProviderProperties provider) { modelProvider = provider; }

    public String effectiveDefaultModel() { return modelProvider.custom() ? modelProvider.getDefaultModel() : model; }

    public String effectiveDefaultReasoningEffort() { return modelProvider.custom() ? null : reasoningEffort; }

    public ModelProviderProperties modelProvider() { return modelProvider; }

    private String cliPath = "copilot";
    private String githubHost = "github.com";
    private String workingDirectory;
    private String copilotHome = "tdw-data/copilot";
    private String model;
    private String reasoningEffort;
    private String clientName = "incidenttracker";
    private Duration sendAndWaitTimeout = Duration.ofMinutes(5);
    private Duration clientStopTimeout = Duration.ofSeconds(20);
    private Duration sessionDeleteTimeout = Duration.ofSeconds(20);
    private Duration modelOptionsTimeout = Duration.ofSeconds(20);
    private Duration modelOptionsCacheTtl = Duration.ofMinutes(10);
    private PermissionMode permissionMode = PermissionMode.APPROVE_ALL;
    private String skillResourceRoot = "copilot/skills";
    private String skillResourceProjectDirectory = System.getProperty("user.dir");
    private List<String> disabledSkills = List.of();
    private ContextTierPolicy contextTier = new ContextTierPolicy();
    private InfiniteSessions infiniteSessions = new InfiniteSessions();
    private ToolSearch toolSearch = new ToolSearch();
    private Telemetry telemetry = new Telemetry();

    @PostConstruct
    public void initializeRuntimeConfiguration() {
        resolvedGithubHost();
        validateContextManagementConfiguration();
        workingDirectory = prepareWorkingDirectory().toString();
        log.info("Copilot CLI working directory prepared path={}", workingDirectory);
        if (telemetry == null || !telemetry.isEnabled()) {
            log.info("Copilot telemetry configured enabled=false");
            return;
        }

        log.info("Copilot telemetry configured exporter={} destination={} sourceName={} captureContent={}",
                telemetry.getExporterType(),
                telemetry.getExporterType() == Telemetry.ExporterType.FILE
                        ? telemetry.prepareDirectory() : telemetry.validatedOtlpEndpoint(),
                telemetry.validatedSourceName(),
                telemetry.isCaptureContent());
    }

    Path prepareWorkingDirectory() {
        if (workingDirectory == null || workingDirectory.isBlank()) {
            throw new IllegalStateException("analysis.ai.copilot.working-directory must not be blank");
        }

        final Path directory;
        try {
            directory = Path.of(workingDirectory.trim()).toAbsolutePath().normalize();
        } catch (InvalidPathException exception) {
            throw new IllegalStateException("Invalid analysis.ai.copilot.working-directory: " + workingDirectory,
                    exception);
        }
        if (directory.getParent() == null) {
            throw new IllegalStateException("analysis.ai.copilot.working-directory cannot be a filesystem root");
        }
        try {
            Files.createDirectories(directory);
        } catch (IOException | SecurityException exception) {
            throw new IllegalStateException(
                    "Cannot create analysis.ai.copilot.working-directory: " + directory,
                    exception
            );
        }
        return directory;
    }

    public String resolvedGithubHost() {
        if (githubHost == null || githubHost.isBlank()) {
            throw new IllegalStateException("analysis.ai.copilot.github-host must not be blank");
        }
        return githubHost.trim();
    }

    public Path resolvedCopilotHome() {
        if (copilotHome == null || copilotHome.isBlank()) {
            throw new IllegalStateException("analysis.ai.copilot.copilot-home must not be blank");
        }

        var path = Path.of(copilotHome.trim()).toAbsolutePath().normalize();
        if (path.getParent() == null) {
            throw new IllegalStateException("analysis.ai.copilot.copilot-home cannot be a filesystem root");
        }
        return path;
    }

    public Path resolvedSkillDirectory() {
        return resolvedCopilotHome().resolve("skills");
    }

    public Path resolvedToolOutputDirectory() {
        return resolvedCopilotHome().resolve("tool-outputs");
    }

    public void validateContextManagementConfiguration() {
        if (toolSearch == null || toolSearch.getDeferThreshold() < 0) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.tool-search.defer-threshold must be zero or positive"
            );
        }
        if (contextTier == null) {
            throw new IllegalStateException("analysis.ai.copilot.context-tier must be configured");
        }
        if (contextTier.getInitialPromptThreshold() <= 0D || contextTier.getInitialPromptThreshold() > 1D) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.context-tier.initial-prompt-threshold must be in (0, 1]"
            );
        }
        if (contextTier.getRuntimeUsageThreshold() <= 0D || contextTier.getRuntimeUsageThreshold() >= 1D) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.context-tier.runtime-usage-threshold must be in (0, 1)"
            );
        }
        if (contextTier.getEstimatedCharactersPerToken() <= 0D) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.context-tier.estimated-characters-per-token must be positive"
            );
        }
        if (contextTier.getReservedTokens() < 0) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.context-tier.reserved-tokens must not be negative"
            );
        }
        if (contextTier.getVerificationTimeout() == null
                || contextTier.getVerificationTimeout().isZero()
                || contextTier.getVerificationTimeout().isNegative()) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.context-tier.verification-timeout must be positive"
            );
        }
        if (infiniteSessions == null) {
            throw new IllegalStateException("analysis.ai.copilot.infinite-sessions must be configured");
        }
        if (infiniteSessions.getBackgroundCompactionThreshold() <= 0D
                || infiniteSessions.getBackgroundCompactionThreshold() >= 1D) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.infinite-sessions.background-compaction-threshold must be in (0, 1)"
            );
        }
        if (infiniteSessions.getBufferExhaustionThreshold() <= 0D
                || infiniteSessions.getBufferExhaustionThreshold() >= 1D) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.infinite-sessions.buffer-exhaustion-threshold must be in (0, 1)"
            );
        }
        if (contextTier.isEnabled()
                && infiniteSessions.isEnabled()
                && contextTier.getRuntimeUsageThreshold() >= infiniteSessions.getBackgroundCompactionThreshold()) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.context-tier.runtime-usage-threshold must be lower than "
                            + "analysis.ai.copilot.infinite-sessions.background-compaction-threshold"
            );
        }
        if (infiniteSessions.getBackgroundCompactionThreshold()
                >= infiniteSessions.getBufferExhaustionThreshold()) {
            throw new IllegalStateException(
                    "analysis.ai.copilot.infinite-sessions.background-compaction-threshold must be lower than "
                            + "analysis.ai.copilot.infinite-sessions.buffer-exhaustion-threshold"
            );
        }
    }

    @Getter
    @Setter
    public static class ContextTierPolicy {

        private boolean enabled = true;
        private double initialPromptThreshold = 0.70D;
        private double runtimeUsageThreshold = 0.90D;
        private double estimatedCharactersPerToken = 3.5D;
        private int reservedTokens = 16_000;
        private Duration verificationTimeout = Duration.ofSeconds(20);
    }

    /**
     * Applies only to sessions whose tools request deferral. Tools are deferred behind tool search
     * when the session has more tools than this value; 0 defers every tool that allows it.
     */
    @Getter
    @Setter
    public static class ToolSearch {

        private int deferThreshold = 0;
    }

    @Getter
    @Setter
    public static class InfiniteSessions {

        private boolean enabled = true;
        private double backgroundCompactionThreshold = 0.95D;
        private double bufferExhaustionThreshold = 0.98D;
    }

    @Getter
    @Setter
    public static class Telemetry {
        private static final Pattern FILE_STEM = Pattern.compile("[a-zA-Z0-9_-][a-zA-Z0-9._-]{0,248}");
        private static final Pattern WINDOWS_DEVICE = Pattern.compile("(?i)(CON|PRN|AUX|NUL|COM[0-9]|LPT[0-9])(\\..*)?");

        private boolean enabled;
        public enum ExporterType { FILE, OTLP_HTTP }

        private ExporterType exporterType = ExporterType.FILE;
        private Path directory = Path.of("tdw-data", "telemetry");
        private String otlpEndpoint;
        private boolean captureContent;
        private String sourceName = "team-delivery-workspace";

        Path prepareDirectory() {
            try {
                return Files.createDirectories(directory.toAbsolutePath().normalize());
            } catch (IOException e) {
                throw new IllegalStateException("Cannot create the Copilot telemetry directory: " + directory, e);
            }
        }

        Path fileForSession(String sessionId) {
            // CLI clients can also resume externally named sessions. Keep their files inside the telemetry directory.
            var fileName = FILE_STEM.matcher(sessionId).matches() && !WINDOWS_DEVICE.matcher(sessionId).matches()
                    ? sessionId
                    : "~" + UUID.nameUUIDFromBytes(sessionId.getBytes(StandardCharsets.UTF_8));
            return prepareDirectory().resolve(fileName + ".jsonl");
        }

        public String validatedOtlpEndpoint() {
            if (otlpEndpoint == null || otlpEndpoint.isBlank()) {
                throw new IllegalStateException(
                        "analysis.ai.copilot.telemetry.otlp-endpoint is required when telemetry is enabled."
                );
            }

            var endpoint = otlpEndpoint.trim();
            try {
                var uri = URI.create(endpoint);
                if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                        || uri.getHost() == null
                        || uri.getRawUserInfo() != null
                        || uri.getRawQuery() != null
                        || uri.getRawFragment() != null
                        || uri.getPath().matches("/v1/(traces|metrics|logs)/?")) {
                    throw new IllegalArgumentException("Unsupported OTLP endpoint URI");
                }
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException(
                        "analysis.ai.copilot.telemetry.otlp-endpoint must be an HTTP(S) base URL without credentials, query or fragment.",
                        exception
                );
            }
            return endpoint;
        }

        public String validatedSourceName() {
            if (sourceName == null || sourceName.isBlank()) {
                throw new IllegalStateException(
                        "analysis.ai.copilot.telemetry.source-name must not be blank when telemetry is enabled."
                );
            }
            return sourceName.trim();
        }
    }
}
