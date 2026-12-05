package pl.mkn.tdw.features.systemassistant.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import pl.mkn.tdw.localworkspace.storage.LocalWorkspaceJsonFileStore;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.regex.Pattern;

/** Undo records contain the original bytes (ciphertext for store), or null for a new file. */
@lombok.extern.slf4j.Slf4j
final class AssistantStorageTransaction {
    private static final Pattern MANAGED = Pattern.compile(
            "catalog\\.json|profiles\\.json|store|contracts/~?[a-z][a-z0-9_]{0,23}\\.yaml|skills/~?[a-z][a-z0-9_]{0,39}/SKILL\\.md");
    private final Path root;
    private final LocalWorkspaceJsonFileStore files;
    private final ObjectMapper mapper;
    private record Original(String path, boolean existed, byte[] bytes) {}
    private record Undo(int version, List<Original> originals) {}

    AssistantStorageTransaction(Path root, LocalWorkspaceJsonFileStore files, ObjectMapper mapper) {
        this.root = root;
        this.files = files;
        this.mapper = mapper;
    }

    Path path(String name) throws IOException {
        if (!MANAGED.matcher(name).matches()) throw new IOException("Invalid storage entry");
        return checkedPath(name);
    }

    private Path checkedPath(String name) throws IOException {
        Path current = root;
        rejectLink(current);
        for (var segment : Path.of(name)) {
            current = current.resolve(segment);
            rejectLink(current);
        }
        return current;
    }

    private void rejectLink(Path entry) throws IOException {
        try {
            var attr = Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (attr.isSymbolicLink() || attr.isOther()) throw new IOException("Unsupported storage entry");
        } catch (NoSuchFileException absent) {
            // The first save creates the workspace directories.
        }
    }

    byte[] current(String name) throws IOException {
        try {
            return Files.readAllBytes(path(name));
        } catch (NoSuchFileException missing) {
            return null;
        }
    }

    void recover() throws IOException {
        var marker = checkedPath(".work/undo.json");
        byte[] journal;
        try {
            journal = Files.readAllBytes(marker);
        } catch (NoSuchFileException missing) {
            cleanTemporaryFiles(marker);
            return;
        }
        var undo = mapper.readValue(journal, Undo.class);
        if (undo.version() != 1 || undo.originals().isEmpty()) throw new IOException("Invalid undo journal");
        for (var original : undo.originals()) {
            path(original.path());
            if (original.existed() != (original.bytes() != null)) throw new IOException("Incomplete undo record");
        }
        for (var original : undo.originals()) {
            replace(original.path(), original.bytes());
            cleanTemporaryFiles(path(original.path()));
        }
        Files.delete(marker);
    }

    private void cleanTemporaryFiles(Path target) {
        String prefix = target.getFileName() + ".tmp-";
        try (var entries = Files.newDirectoryStream(target.getParent(), prefix + "*")) {
            for (var entry : entries) {
                var suffix = entry.getFileName().toString().substring(prefix.length());
                if (suffix.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
                        && Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) Files.deleteIfExists(entry);
            }
        } catch (NoSuchFileException absent) {
            // No temporary files before the first save.
        } catch (IOException cleanupFailure) {
            log.warn("Unable to clean temporary files for {}", target.getFileName());
        }
    }

    void apply(Map<String, byte[]> desired) throws IOException {
        var originals = new ArrayList<Original>();
        for (var entry : desired.entrySet()) {
            var before = current(entry.getKey());
            if (!Arrays.equals(before, entry.getValue())) originals.add(new Original(entry.getKey(), before != null, before));
        }
        if (originals.isEmpty()) return;
        var marker = checkedPath(".work/undo.json");
        files.writeBytesAtomic(marker, mapper.writeValueAsBytes(new Undo(1, originals)));
        try {
            for (var original : originals) replace(original.path(), desired.get(original.path()));
            Files.delete(marker);
        } catch (IOException | RuntimeException failure) {
            try {
                recover();
            } catch (IOException | RuntimeException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            throw failure;
        }
    }

    private void replace(String name, byte[] bytes) throws IOException {
        var target = path(name);
        if (bytes == null) Files.deleteIfExists(target);
        else files.writeBytesAtomic(target, bytes);
    }
}
