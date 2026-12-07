package pl.mkn.tdw.integrations.httpauth.adapter.script;

import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Kernel32;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;

@Component
public final class DomainScripts {
    private final Path directory;

    public DomainScripts(@Value("${tdw.workspace.directory:tdw-data}") Path workspace) throws IOException {
        directory = workspace.toAbsolutePath().normalize().resolve("system-assistant/domain-scripts");
        checkDirectories(directory);
        for (var resource : new PathMatchingResourcePatternResolver().getResources("classpath*:system-assistant/domain-scripts/*.ps1")) {
            String name = resource.getFilename();
            if (!HttpAuthProfile.validScriptFileName(name)) throw new IOException("Niepoprawna nazwa zasobu PowerShell.");
            Path target = directory.resolve(name);
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) continue;
            try (var stream = resource.getInputStream()) {
                Files.copy(stream, target);
            } catch (FileAlreadyExistsException ignored) { }
        }
    }

    private static void checkDirectories(Path path) throws IOException {
        if (path.getParent() != null) checkDirectories(path.getParent());
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            try { Files.createDirectory(path); } catch (FileAlreadyExistsException ignored) { }
        }
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || linked(path))
            throw new IOException("Niedostępny katalog skryptów.");
    }

    private static boolean linked(Path path) {
        return Files.isSymbolicLink(path) || (Platform.isWindows()
                && (Kernel32.INSTANCE.GetFileAttributes(path.toString()) & 0x400) != 0);
    }

    private boolean selectable(Path path) {
        return HttpAuthProfile.validScriptFileName(path.getFileName().toString())
                && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && !linked(path);
    }

    public List<String> names() {
        try {
            checkDirectories(directory);
            try (var files = Files.list(directory)) {
                return files.filter(this::selectable).map(p -> p.getFileName().toString()).sorted().toList();
            }
        } catch (IOException e) { throw new HttpAuthException("Nie można odczytać katalogu metod domenowych."); }
    }

    public String read(String name) {
        if (!HttpAuthProfile.validScriptFileName(name)) throw new HttpAuthException("Niepoprawna nazwa metody domenowej.");
        try {
            checkDirectories(directory);
            Path file = directory.resolve(name);
            if (selectable(file)) return Files.readString(file);
        } catch (IOException ignored) { }
        throw new HttpAuthException("Niedostępna metoda domenowa: " + name.substring(0, name.lastIndexOf('.')));
    }
}
