package pl.mkn.tdw.integrations.httpauth.adapter.script;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.*;

class DomainScriptsTest {
    @TempDir Path workspace;

    @Test void installsMissingSeedsPreservesLocalEditsAndListsManualChanges() throws Exception {
        var scripts = new DomainScripts(workspace);
        Path dir = workspace.resolve("system-assistant/domain-scripts");
        var bundledExample = new ClassPathResource("system-assistant/domain-scripts/example.ps1")
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(scripts.read("example.ps1")).isEqualTo(bundledExample);
        Files.writeString(dir.resolve("example.ps1"), "# local");
        Files.writeString(dir.resolve("custom.ps1"), "# custom");
        Files.writeString(dir.resolve("notes.txt"), "notes");
        assertThat(new DomainScripts(workspace).read("example.ps1")).isEqualTo("# local");
        assertThat(scripts.names()).containsExactly("custom.ps1", "example.ps1");
        Files.delete(dir.resolve("example.ps1"));
        assertThat(scripts.names()).containsExactly("custom.ps1");
        assertThat(new DomainScripts(workspace).read("example.ps1")).isEqualTo(bundledExample);
        for (String invalid : new String[]{"../outside.ps1", "C:\\\\unsafe.ps1", "NUL.ps1", "alias:stream.ps1"})
            assertThatThrownBy(() -> scripts.read(invalid)).hasMessageContaining("nazwa");
    }

    @Test void refusesLinkedDirectoryBeforeListingOrReading() throws Exception {
        var scripts = new DomainScripts(workspace);
        Path root = workspace.resolve("system-assistant/domain-scripts");
        Path real = Files.move(root, root.resolveSibling("moved"));
        if (com.sun.jna.Platform.isWindows()) {
            var command = new ProcessBuilder("cmd.exe", "/d", "/c", "mklink", "/J", root.toString(), real.toString()).start();
            assertThat(command.waitFor()).isZero();
        } else Files.createSymbolicLink(root, real);
        try {
            assertThatThrownBy(scripts::names).hasMessageContaining("katalogu");
            assertThatThrownBy(() -> scripts.read("example.ps1")).hasMessage("Niedostępna metoda domenowa: example");
        } finally { Files.delete(root); }
    }
}
