package pl.mkn.tdw.aiplatform.copilot.runtime.context;

import org.junit.jupiter.api.Test;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotModelSelection;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotRunRequest;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSdkProperties;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSessionConfigRequest;
import pl.mkn.tdw.aiplatform.copilot.runtime.options.CopilotModelOption;
import pl.mkn.tdw.aiplatform.copilot.runtime.options.CopilotModelOptionsResponse;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSessionConfigFactory;
import pl.mkn.tdw.shared.ai.AnalysisAiActivityEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CopilotInitialContextModelSelectorTest {

    private static final CopilotModelSelection OVERFLOW = new CopilotModelSelection("crm-extended", "high");
    private static final CopilotSessionConfigRequest DEFAULT_SESSION = new CopilotSessionConfigRequest(
            "crm-session", List.of(), List.of(), new CopilotModelSelection("crm-default", "low"), "No tools", false);
    // The test estimator counts one token per character.
    private static final int PLATFORM_TOKENS = CopilotSessionConfigFactory.systemMessage(DEFAULT_SESSION).getContent().length();

    @Test
    void shouldKeepDefaultBelowWindowAndPublishDecisionBeforeReturningRequest() {
        var events = new ArrayList<AnalysisAiActivityEvent>();
        var input = request(69, events);
        var result = selector(settings(), models(false)).select(input, OVERFLOW);
        assertThat(result.sessionConfigRequest().modelSelection()).isEqualTo(new CopilotModelSelection("crm-default", "low"));
        assertThat(result.prompt()).isEqualTo(input.prompt());
        assertThat(result.artifactContents()).isEqualTo(input.artifactContents());
        assertThat(result.sessionConfigRequest().skillsEnabled()).isFalse();
        assertThat(result.sessionConfigRequest().tools()).isEmpty();
        assertThat(events).singleElement().satisfies(event -> assertThat(event.details())
                .containsEntry("selectedModel", "crm-default")
                .containsEntry("estimatedInitialTokens", PLATFORM_TOKENS + 79L));
    }

    @Test
    void shouldSelectOverflowAtConservativeBoundaryWithItsOwnReasoning() {
        var events = new ArrayList<AnalysisAiActivityEvent>();
        var result = selector(settings(), models(false)).select(request(90, events), OVERFLOW);
        assertThat(result.sessionConfigRequest().modelSelection()).isEqualTo(OVERFLOW);
        assertThat(result.sessionConfigRequest().contextTierPreference()).isEqualTo(CopilotContextTierPreference.LONG_CONTEXT_REQUIRED);
        assertThat(events).singleElement().satisfies(event -> assertThat(event.details())
                .containsEntry("reasoningEffort", "high")
                .containsEntry("estimatedInitialTokens", PLATFORM_TOKENS + 100L));
    }

    @Test
    void shouldKeepDefaultWithLongContextEvenWhenOverflowIsUnavailable() {
        var result = selector(settings(), models(true)).select(request(100, new ArrayList<>()),
                new CopilotModelSelection("crm-absent", "high"));
        assertThat(result.sessionConfigRequest().modelSelection().model()).isEqualTo("crm-default");
        assertThat(result.sessionConfigRequest().contextTierPreference()).isEqualTo(CopilotContextTierPreference.LONG_CONTEXT_REQUIRED);
    }

    @Test
    void shouldRespectInputLimitEvenWhenTotalWindowHasSpace() {
        var limited = new CopilotModelOption("crm-default", "CRM", true, List.of("low"), "low",
                PLATFORM_TOKENS + 200, 0, "", null, PLATFORM_TOKENS + 50, 0);
        var result = selector(settings(), List.of(limited, models(false).get(1)))
                .select(request(50, new ArrayList<>()), OVERFLOW);
        assertThat(result.sessionConfigRequest().modelSelection()).isEqualTo(OVERFLOW);
    }

    @Test
    void shouldCountDurableInstructionsAndReserveButNotDiagnosticArtifactsTwice() {
        var input = request(30, new ArrayList<>());
        input = input.withSessionConfigRequest(input.sessionConfigRequest().withDurableSystemInstructions("C".repeat(60)));
        var result = selector(settings(), models(false)).select(input, OVERFLOW);
        assertThat(result.sessionConfigRequest().modelSelection()).isEqualTo(OVERFLOW);
        assertThat(result.sessionConfigRequest().durableSystemInstructions()).hasSize(60);
    }

    @Test
    void countsCustomSectionsAndPreservesThemWhenSelectingOverflow() {
        var input = request(1, new ArrayList<>());
        var efficiency = "Batch independent CRM lookups. ".repeat(5);
        input = input.withSessionConfigRequest(DEFAULT_SESSION.withNativeToolInstructions(efficiency));
        var result = selector(settings(), models(false)).select(input, OVERFLOW).sessionConfigRequest();
        assertThat(result.modelSelection()).isEqualTo(OVERFLOW);
        assertThat(result.toolEfficiencyInstructions()).isEqualTo(efficiency);
    }

    @Test
    void shouldRejectMaterialBeyondExtendedWindowBeforeSessionPreparation() {
        assertThatThrownBy(() -> selector(settings(), models(false)).select(request(990, new ArrayList<>()), OVERFLOW))
                .isInstanceOf(CopilotRequiredContextTierException.class).hasMessageContaining("rozszerzone okno");
    }

    @Test
    void shouldRejectUnknownDefaultAndUnknownCapacity() {
        assertThatThrownBy(() -> selector(settings(), List.of()).select(request(1, new ArrayList<>()), OVERFLOW))
                .hasMessageContaining("nie potwierdza modelu");
        var unknown = new CopilotModelOption("crm-default", "CRM", true, List.of("low"), "low", 0, 0);
        assertThatThrownBy(() -> selector(settings(), List.of(unknown)).select(request(1, new ArrayList<>()), OVERFLOW))
                .hasMessageContaining("Brak wiarygodnego limitu");
    }

    @Test
    void shouldRejectUnsupportedReasoningAndOverflowWithoutTier() {
        assertThatThrownBy(() -> selector(settings(), models(false)).select(request(100, new ArrayList<>()),
                new CopilotModelSelection("crm-extended", "invalid"))).hasMessageContaining("reasoning effort");
        assertThatThrownBy(() -> selector(settings(), models(false)).select(request(100, new ArrayList<>()),
                new CopilotModelSelection("crm-default", "low"))).hasMessageContaining("wymaganego long_context");
    }

    @Test
    void shouldRejectRequiredTierWhenPlatformPolicyIsDisabled() {
        var properties = settings();
        properties.getContextTier().setEnabled(false);
        assertThatThrownBy(() -> selector(properties, models(false)).select(request(100, new ArrayList<>()), OVERFLOW))
                .hasMessageContaining("wymaganego long_context");
        assertThat(selector(properties, models(false)).select(request(1, new ArrayList<>()), OVERFLOW)
                .sessionConfigRequest().modelSelection().model()).isEqualTo("crm-default");
    }

    @Test
    void selectsNativeLargeWindowUsingTheConfiguredPromptBudget() {
        var sdk = settings();
        var provider = sdk.modelProvider();
        provider.setMode(pl.mkn.tdw.aiplatform.copilot.runtime.ModelProviderProperties.Mode.OPENAI_COMPATIBLE);
        provider.setModels(Map.of("crm-extended", new pl.mkn.tdw.aiplatform.copilot.runtime.ModelProviderProperties.Capabilities(
                PLATFORM_TOKENS + 200, PLATFORM_TOKENS + 180, true, List.of("high"))));
        var catalogs = List.of(models(false).get(0), new CopilotModelOption("crm-extended", "extended", true,
                List.of("high"), null, PLATFORM_TOKENS + 200, 0, "", null, PLATFORM_TOKENS + 180, 0));
        var selector = selector(sdk, catalogs);
        assertThat(selector.select(request(90, new ArrayList<>()), OVERFLOW).sessionConfigRequest().modelSelection()).isEqualTo(OVERFLOW);
        assertThatThrownBy(() -> selector.select(request(185, new ArrayList<>()), OVERFLOW))
                .isInstanceOf(CopilotRequiredContextTierException.class);
    }

    private CopilotSdkProperties settings() {
        var properties = new CopilotSdkProperties();
        properties.getContextTier().setEstimatedCharactersPerToken(1);
        properties.getContextTier().setReservedTokens(10);
        return properties;
    }

    private List<CopilotModelOption> models(boolean defaultExtended) {
        return List.of(
                new CopilotModelOption("crm-default", "CRM default", true, List.of("low"), "low",
                        PLATFORM_TOKENS + 100, defaultExtended ? PLATFORM_TOKENS + 1000 : 0),
                new CopilotModelOption("crm-extended", "CRM extended", true, List.of("high"), "high",
                        PLATFORM_TOKENS + 200, PLATFORM_TOKENS + 1000)
        );
    }

    private CopilotInitialContextModelSelector selector(CopilotSdkProperties properties, List<CopilotModelOption> models) {
        return new CopilotInitialContextModelSelector(properties,
                auth -> new CopilotModelOptionsResponse(null, null, List.of(), models));
    }

    private CopilotRunRequest request(int characters, List<AnalysisAiActivityEvent> events) {
        return new CopilotRunRequest("crm-run", "C".repeat(characters), DEFAULT_SESSION,
                Map.of("crm.md", "Diagnostic projection already embedded in the prompt"), null, events::add);
    }
}
