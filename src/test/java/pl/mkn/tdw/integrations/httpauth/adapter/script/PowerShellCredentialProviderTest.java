package pl.mkn.tdw.integrations.httpauth.adapter.script;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.*;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

@EnabledOnOs(OS.WINDOWS)
class PowerShellCredentialProviderTest {
    private final PowerShellCredentialProvider provider = new PowerShellCredentialProvider();

    @Test void boundsBothOutputStreamsAndHidesTheirContent() {
        var script = "[Console]::Error.Write('fixture-secret' * 6000); '{\"token\":\"fixture\"}'";
        assertThatThrownBy(() -> provider.obtain(script, Clock.systemUTC()))
                .isInstanceOf(HttpAuthException.class).hasMessageNotContaining("fixture").hasNoCause();
    }

    @Test void interruptsTimedOutProcessTree(@org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) throws Exception {
        var pidFile = directory.resolve("child.txt");
        var script = """
                $child = Start-Process -FilePath "$PSHOME/powershell.exe" -ArgumentList '-NoProfile -NonInteractive -Command Start-Sleep 120' -WindowStyle Hidden -PassThru
                [IO.File]::WriteAllText('%s', $child.Id.ToString())
                Start-Sleep 120
                """.formatted(pidFile.toString().replace("'", "''"));
        assertThatThrownBy(() -> provider.obtain(script, Clock.systemUTC(), Duration.ofSeconds(8)))
                .isInstanceOf(HttpAuthException.class);
        assertThat(pidFile).exists();
        var pid = Long.parseLong(java.nio.file.Files.readString(pidFile));
        var child = ProcessHandle.of(pid);
        if (child.isPresent()) child.get().onExit().get(5, java.util.concurrent.TimeUnit.SECONDS);
        assertThat(child.map(ProcessHandle::isAlive).orElse(false)).isFalse();
    }
}
