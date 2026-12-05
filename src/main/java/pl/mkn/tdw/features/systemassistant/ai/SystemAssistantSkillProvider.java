package pl.mkn.tdw.features.systemassistant.ai;

import com.github.copilot.SkillProvider;
import com.github.copilot.SkillProviderDescriptor;
import pl.mkn.tdw.features.systemassistant.config.AssistantSkillDocument;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConfiguration.Skill;

import java.util.List;
import java.util.concurrent.CompletableFuture;

record SystemAssistantSkillProvider(List<Skill> skills) implements SkillProvider {
    SystemAssistantSkillProvider {
        skills = List.copyOf(skills);
    }

    @Override
    public CompletableFuture<List<SkillProviderDescriptor>> listSkills() {
        var descriptors = skills.stream().map(skill ->
                new SkillProviderDescriptor(skill.id(), skill.description(), null, null, null)).toList();
        return CompletableFuture.completedFuture(descriptors);
    }

    @Override
    public CompletableFuture<String> readSkill(String name) {
        var document = skills.stream().filter(skill -> skill.id().equals(name)).findFirst().map(AssistantSkillDocument::render);
        return CompletableFuture.completedFuture(document.orElse(null));
    }
}
