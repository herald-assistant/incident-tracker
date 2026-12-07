package pl.mkn.tdw;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSdkProperties;
import pl.mkn.tdw.aiplatform.copilot.runtime.ModelProviderProperties;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotPatSource;
import pl.mkn.tdw.aiplatform.copilot.runtime.options.CopilotModelOptionsProvider;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSdkModelLister;
import pl.mkn.tdw.aiplatform.copilot.runtime.options.CopilotSdkModelOptionsProvider;
import pl.mkn.tdw.aiplatform.copilot.runtime.options.OpenAiCompatibleModelCatalog;
import pl.mkn.tdw.features.deliverycomplexityassessment.DeliveryComplexityAssessmentProperties;
import pl.mkn.tdw.features.deliveryscopecomplexity.DeliveryScopeComplexityProperties;
import pl.mkn.tdw.features.operationalcontextassistance.ai.OperationalContextAssistanceAiProperties;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PlatformModelProviderConfigurationTest {
    @TempDir Path home;

    @Test
    void switchesCatalogAtStartupAndKeepsExplicitFeatureModels() {
        var application = new ApplicationContextRunner().withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
                .withBean(CopilotSdkModelLister.class, () -> mock(CopilotSdkModelLister.class))
                .withBean(CopilotPatSource.class, () -> () -> null)
                .withUserConfiguration(ModelProviderProperties.class, CopilotSdkProperties.class,
                        OpenAiCompatibleModelCatalog.class, CopilotSdkModelOptionsProvider.class,
                        DeliveryComplexityAssessmentProperties.class, DeliveryScopeComplexityProperties.class,
                        OperationalContextAssistanceAiProperties.class)
                .withPropertyValues("analysis.ai.copilot.working-directory=" + home,
                        "analysis.ai.model-provider.base-url=https://a.example/v1", "analysis.ai.model-provider.api-key=fixture",
                        "analysis.ai.model-provider.default-model=team-base",
                        "delivery-complexity-assessment.ai.default-model=team-small",
                        "analysis.operational-context-assistance.ai.model=team-large",
                        "delivery-scope-complexity.ai.long-context-model=team-large",
                        "analysis.ai.model-provider.models[team-large].context-window-tokens=128000",
                        "analysis.ai.model-provider.models[team-large].max-prompt-tokens=96000",
                        "analysis.ai.model-provider.models[team-large].long-context=true");
        application.withPropertyValues("analysis.ai.model-provider.mode=openai-compatible").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(CopilotModelOptionsProvider.class)).isInstanceOf(OpenAiCompatibleModelCatalog.class);
            var sdk = context.getBean(CopilotSdkProperties.class);
            assertThat(sdk.modelProvider().getModels().get("team-large").maxPromptTokens()).isEqualTo(96000);
            assertThat(context.getBean(DeliveryComplexityAssessmentProperties.class).getAi().getDefaultModel()).isEqualTo("team-small");
            assertThat(context.getBean(DeliveryScopeComplexityProperties.class).getAi().getLongContextModel()).isEqualTo("team-large");
            assertThat(context.getBean(OperationalContextAssistanceAiProperties.class).getModel()).isEqualTo("team-large");
        });
        application.withPropertyValues("analysis.ai.model-provider.mode=copilot").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(CopilotModelOptionsProvider.class)).isInstanceOf(CopilotSdkModelOptionsProvider.class);
            assertThat(context.getBean(DeliveryScopeComplexityProperties.class).getAi().getLongContextModel()).isEqualTo("team-large");
        });
    }
}
