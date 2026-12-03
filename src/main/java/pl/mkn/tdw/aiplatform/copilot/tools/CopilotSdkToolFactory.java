package pl.mkn.tdw.aiplatform.copilot.tools;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.copilot.rpc.ToolDefinition;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Component;
import pl.mkn.tdw.aiplatform.copilot.tools.context.CopilotToolSessionContext;
import pl.mkn.tdw.aiplatform.copilot.tools.description.CopilotToolDescriptionContext;
import pl.mkn.tdw.aiplatform.copilot.tools.description.CopilotToolDescriptionCustomizer;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CopilotSdkToolFactory {

    private final List<ToolCallbackProvider> toolCallbackProviders;
    private final ObjectMapper objectMapper;
    private final List<CopilotToolDescriptionCustomizer> descriptionCustomizers;
    private final CopilotToolInvocationHandler invocationHandler;

    public List<ToolDefinition> createToolDefinitions(
            CopilotToolSessionContext sessionContext,
            CopilotToolDescriptionContext descriptionContext
    ) {
        return createToolDefinitions(sessionContext, descriptionContext, List.of());
    }

    /** Includes callbacks owned by one Copilot session without publishing them as application MCP tools. */
    public List<ToolDefinition> createToolDefinitions(
            CopilotToolSessionContext sessionContext,
            CopilotToolDescriptionContext descriptionContext,
            List<ToolCallback> sessionCallbacks
    ) {
        return definitions(sessionContext, descriptionContext, toolCallbackProviders, sessionCallbacks);
    }

    /** Uses only callbacks supplied by the session, without loading the global MCP catalog. */
    public List<ToolDefinition> createSessionToolDefinitions(
            CopilotToolSessionContext sessionContext,
            CopilotToolDescriptionContext descriptionContext,
            List<ToolCallback> sessionCallbacks
    ) {
        return definitions(sessionContext, descriptionContext, List.of(), sessionCallbacks);
    }

    private List<ToolDefinition> definitions(CopilotToolSessionContext sessionContext,
                                             CopilotToolDescriptionContext descriptionContext,
                                             List<ToolCallbackProvider> providers,
                                             List<ToolCallback> sessionCallbacks) {
        return toolCallbacksByName(providers, sessionCallbacks).values().stream()
                .sorted(Comparator.comparing(callback -> callback.getToolDefinition().name()))
                .map(callback -> toCopilotToolDefinition(callback, sessionContext, descriptionContext))
                .toList();
    }

    private Map<String, ToolCallback> toolCallbacksByName(List<ToolCallbackProvider> providers, List<ToolCallback> sessionCallbacks) {
        var callbacksByName = new LinkedHashMap<String, ToolCallback>();

        for (var provider : providers) {
            for (var callback : provider.getToolCallbacks()) {
                callbacksByName.putIfAbsent(callback.getToolDefinition().name(), callback);
            }
        }

        if (sessionCallbacks != null) {
            for (var callback : sessionCallbacks) {
                if (callback == null || callbacksByName.putIfAbsent(
                        callback.getToolDefinition().name(), callback) != null) {
                    throw new IllegalArgumentException("A session tool callback is missing or duplicates a registered tool.");
                }
            }
        }

        return callbacksByName;
    }

    private ToolDefinition toCopilotToolDefinition(
            ToolCallback callback,
            CopilotToolSessionContext sessionContext,
            CopilotToolDescriptionContext descriptionContext
    ) {
        var springToolDefinition = callback.getToolDefinition();
        var customizedDescription = customizeDescription(
                descriptionContext,
                springToolDefinition.name(),
                springToolDefinition.description()
        );

        return ToolDefinition.createSkipPermission(
                springToolDefinition.name(),
                customizedDescription,
                parseInputSchema(springToolDefinition.inputSchema()),
                invocation -> invocationHandler.invokeSpringToolCallback(callback, invocation, sessionContext)
        );
    }

    private String customizeDescription(
            CopilotToolDescriptionContext descriptionContext,
            String toolName,
            String description
    ) {
        var effectiveDescriptionContext = descriptionContext != null
                ? descriptionContext
                : CopilotToolDescriptionContext.empty();
        var customizedDescription = description != null ? description : "";
        for (var customizer : descriptionCustomizers) {
            customizedDescription = customizer.customize(
                    effectiveDescriptionContext,
                    toolName,
                    customizedDescription
            );
            if (customizedDescription == null) {
                customizedDescription = "";
            }
        }
        return customizedDescription;
    }

    private Map<String, Object> parseInputSchema(String inputSchema) {
        if (inputSchema == null || inputSchema.isBlank()) {
            return Map.of(
                    "type", "object",
                    "properties", Map.of()
            );
        }

        try {
            return objectMapper.readValue(inputSchema, Map.class);
        }
        catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Failed to parse Spring tool input schema.", exception);
        }
    }

}
