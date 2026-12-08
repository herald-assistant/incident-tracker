package pl.mkn.tdw.aiplatform.copilot.runtime;

import java.util.Objects;
import com.github.copilot.SkillProvider;
import com.github.copilot.rpc.ToolDefinition;
import pl.mkn.tdw.aiplatform.copilot.runtime.context.CopilotContextTierPreference;

import java.util.List;

public record CopilotSessionConfigRequest(
        String sessionId,
        List<ToolDefinition> tools,
        List<String> availableToolNames,
        CopilotModelSelection modelSelection,
        String deniedToolUseMessage,
        boolean skillsEnabled,
        String durableSystemInstructions,
        String toolEfficiencyInstructions,
        CopilotContextTierPreference contextTierPreference,
        SkillProvider skillProvider
) {

    public static final String SKILL_TOOL_NAME = "skill";
    public static final String DEFAULT_DENIED_TOOL_USE_MESSAGE =
            "Use only the explicitly enabled tools for this session.";

    public CopilotSessionConfigRequest(
            String sessionId,
            List<ToolDefinition> tools,
            List<String> availableToolNames,
            CopilotModelSelection modelSelection,
            String deniedToolUseMessage
    ) {
        this(sessionId, tools, availableToolNames, modelSelection, deniedToolUseMessage, true);
    }

    public CopilotSessionConfigRequest(
            String sessionId,
            List<ToolDefinition> tools,
            List<String> availableToolNames,
            CopilotModelSelection modelSelection,
            String deniedToolUseMessage,
            boolean skillsEnabled
    ) {
        this(
                sessionId,
                tools,
                availableToolNames,
                modelSelection,
                deniedToolUseMessage,
                skillsEnabled,
                null,
                null,
                CopilotContextTierPreference.AUTO, null
        );
    }

    public CopilotSessionConfigRequest {
        if (!hasText(sessionId)) {
            throw new IllegalArgumentException("sessionId must not be blank");
        }
        tools = tools != null ? List.copyOf(tools) : List.of();
        availableToolNames = availableToolNames != null ? List.copyOf(availableToolNames) : List.of();
        modelSelection = modelSelection != null ? modelSelection : CopilotModelSelection.DEFAULT;
        deniedToolUseMessage = hasText(deniedToolUseMessage)
                ? deniedToolUseMessage
                : DEFAULT_DENIED_TOOL_USE_MESSAGE;
        contextTierPreference = contextTierPreference != null
                ? contextTierPreference
                : CopilotContextTierPreference.AUTO;
    }

    public List<String> effectiveAvailableToolNames() {
        var effectiveToolNames = new java.util.ArrayList<>(availableToolNames.stream()
                .filter(toolName -> skillsEnabled || !SKILL_TOOL_NAME.equals(toolName))
                .toList());
        if (skillsEnabled && !effectiveToolNames.contains(SKILL_TOOL_NAME)) {
            effectiveToolNames.add(SKILL_TOOL_NAME);
        }
        return List.copyOf(effectiveToolNames);
    }

    public boolean skillToolAvailable() {
        return effectiveAvailableToolNames().contains(SKILL_TOOL_NAME);
    }

    public CopilotSessionConfigRequest withDurableSystemInstructions(String instructions) {
        return new CopilotSessionConfigRequest(
                sessionId,
                tools,
                availableToolNames,
                modelSelection,
                deniedToolUseMessage,
                skillsEnabled,
                instructions,
                toolEfficiencyInstructions,
                contextTierPreference, skillProvider
        );
    }

    /** Retains the SDK tool instructions and supplies the feature's own tool-efficiency policy. */
    public CopilotSessionConfigRequest withNativeToolInstructions(String efficiencyInstructions) {
        if (!hasText(efficiencyInstructions)) {
            throw new IllegalArgumentException("Tool efficiency instructions must not be blank");
        }
        return new CopilotSessionConfigRequest(sessionId, tools, availableToolNames, modelSelection,
                deniedToolUseMessage, skillsEnabled, durableSystemInstructions, efficiencyInstructions,
                contextTierPreference, skillProvider);
    }

    public CopilotSessionConfigRequest withContextTierPreference(CopilotContextTierPreference preference) {
        return new CopilotSessionConfigRequest(
                sessionId,
                tools,
                availableToolNames,
                modelSelection,
                deniedToolUseMessage,
                skillsEnabled,
                durableSystemInstructions,
                toolEfficiencyInstructions,
                preference, skillProvider
        );
    }

    public CopilotSessionConfigRequest withSkillProvider(SkillProvider provider, boolean hasSkills) {
        return new CopilotSessionConfigRequest(sessionId, tools, availableToolNames, modelSelection,
                deniedToolUseMessage, hasSkills, durableSystemInstructions, toolEfficiencyInstructions,
                contextTierPreference, Objects.requireNonNull(provider));
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
    public CopilotSessionConfigRequest withModelSelection(CopilotModelSelection selection) {
        return new CopilotSessionConfigRequest(sessionId, tools, availableToolNames, selection,
                deniedToolUseMessage, skillsEnabled, durableSystemInstructions, toolEfficiencyInstructions,
                contextTierPreference, skillProvider);
    }

}
