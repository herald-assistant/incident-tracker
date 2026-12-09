package pl.mkn.tdw.integrations.httpauth.adapter.script;

import com.sun.jna.Platform;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;
import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class PowerShellCredentialProvider {
    // Both streams use UTF-8. ReadToEnd holds execution until the parent closes stdin.
    private static final String BOOTSTRAP = """
            $ErrorActionPreference = 'Stop'
            [Console]::InputEncoding = [Text.UTF8Encoding]::new($false)
            [Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
            try { & ([ScriptBlock]::Create([Console]::In.ReadToEnd())) } catch { exit 1 }
            """;

    public HttpCredential obtain(String script, Clock clock) {
        return obtain(script, clock, Duration.ofSeconds(60));
    }

    HttpCredential obtain(String script, Clock clock, Duration timeout) {
        return obtain(script, clock, timeout, "local-test");
    }

    public HttpCredential obtain(String script, Clock clock, Duration timeout, String origin) {
        if (!Platform.isWindows()) throw new HttpAuthException("Uwierzytelnianie domenowe wymaga systemu Windows.");
        var executable = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        var executor = Executors.newFixedThreadPool(3, runnable -> {
            var thread = new Thread(runnable, "http-auth-script-io");
            thread.setDaemon(true);
            return thread;
        });
        Process child = null;
        try {
            var builder = new ProcessBuilder(executable.toString(), "-NoLogo", "-NoProfile", "-NonInteractive",
                    "-Command", BOOTSTRAP);
            builder.environment().put("TDW_AUTH_API_ORIGIN", origin);
            Process process = builder.start();
            child = process;
            try (var group = new WindowsProcessGroup(process)) {
                long deadline = System.nanoTime() + timeout.toNanos();
                var budget = new AtomicInteger(65536);
                var output = new ByteArrayOutputStream();
                var done = new ExecutorCompletionService<Void>(executor);
                done.submit(() -> { drain(process.getInputStream(), output, budget); return null; });
                done.submit(() -> { drain(process.getErrorStream(), OutputStream.nullOutputStream(), budget); return null; });
                done.submit(() -> {
                    try (var input = process.getOutputStream()) { input.write(script.getBytes(StandardCharsets.UTF_8)); }
                    return null;
                });
                for (int i = 0; i < 3; i++) {
                    var completed = done.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                    if (completed == null) throw new TimeoutException();
                    completed.get();
                }
                if (!process.waitFor(deadline - System.nanoTime(), TimeUnit.NANOSECONDS) || process.exitValue() != 0)
                    throw failure();
                return ScriptCredentialParser.parse(output.toByteArray(), clock);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw failure();
        } catch (IOException | ExecutionException | TimeoutException ignored) {
            throw failure();
        } finally {
            if (child != null) child.destroyForcibly();
            executor.shutdownNow();
        }
    }

    private static void drain(InputStream stream, OutputStream target, AtomicInteger budget) throws IOException {
        try (stream) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (budget.addAndGet(-count) < 0) throw new IOException("Output limit");
                target.write(buffer, 0, count);
            }
        }
    }

    private static HttpAuthException failure() {
        return new HttpAuthException("Nie udało się uzyskać poświadczeń domenowych.");
    }
}
