package pl.mkn.tdw.integrations.httpauth.adapter.script;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.win32.StdCallLibrary;
import java.io.IOException;

/** Attach the still-idle interpreter before delivering any operator code to stdin. */
final class WindowsProcessGroup implements AutoCloseable {
    interface Jobs extends StdCallLibrary {
        HANDLE CreateJobObjectW(Pointer attributes, Pointer name);
        boolean AssignProcessToJobObject(HANDLE job, HANDLE process);
        boolean TerminateJobObject(HANDLE job, int exitCode);
    }

    private static final Jobs JOBS = Native.load("kernel32", Jobs.class);
    private final HANDLE job;

    WindowsProcessGroup(Process process) throws IOException {
        job = JOBS.CreateJobObjectW(null, null);
        if (job == null) throw new IOException("Job object unavailable");
        // AssignProcessToJobObject requires PROCESS_SET_QUOTA and PROCESS_TERMINATE.
        HANDLE handle = Kernel32.INSTANCE.OpenProcess(0x0100 | 0x0001, false, (int) process.pid());
        try {
            if (handle == null || !JOBS.AssignProcessToJobObject(job, handle)) {
                Kernel32.INSTANCE.CloseHandle(job);
                throw new IOException("Cannot attach process to job");
            }
        } finally {
            if (handle != null) Kernel32.INSTANCE.CloseHandle(handle);
        }
    }

    @Override public void close() {
        try { JOBS.TerminateJobObject(job, 1); }
        finally { Kernel32.INSTANCE.CloseHandle(job); }
    }
}
