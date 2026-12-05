package pl.mkn.tdw.features.systemassistant.config;

import com.fasterxml.jackson.core.io.JsonStringEncoder;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConfiguration.Skill;

import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class AssistantSkillDocument {
    private static final Pattern FRONTMATTER = Pattern.compile("\\A---\\r?\\n(.*?)^---\\r?\\n", Pattern.DOTALL | Pattern.MULTILINE);

    private AssistantSkillDocument() {}

    public static String render(Skill skill) {
        return "---\nname: " + quote(skill.id()) + "\ndescription: " + quote(skill.description()) + "\n---\n" + skill.content();
    }

    private static String quote(String text) {
        return "\"" + new String(JsonStringEncoder.getInstance().quoteAsString(text)) + "\"";
    }

    static Skill parse(String id, String label, String document) {
        var header = FRONTMATTER.matcher(document);
        if (!header.find()) throw new IllegalArgumentException("Brak nagłówka SKILL.md");
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        var metadata = new Yaml(new SafeConstructor(options)).load(header.group(1));
        if (!(metadata instanceof Map<?, ?> fields) || !fields.keySet().equals(Set.of("name", "description"))
                || !id.equals(fields.get("name")) || !(fields.get("description") instanceof String description))
            throw new IllegalArgumentException("Niepoprawny nagłówek SKILL.md");
        return new Skill(id, label, description, document.substring(header.end()));
    }
}
