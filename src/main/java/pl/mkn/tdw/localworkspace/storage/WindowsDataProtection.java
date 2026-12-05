package pl.mkn.tdw.localworkspace.storage;

import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Crypt32Util;
import static com.sun.jna.platform.win32.WinCrypt.CRYPTPROTECT_UI_FORBIDDEN;

/** Windows DPAPI, bound to the current user without an interactive prompt. */
public final class WindowsDataProtection {
    private WindowsDataProtection() {}

    public static byte[] protect(byte[] data) {
        requireWindows();
        return Crypt32Util.cryptProtectData(data, CRYPTPROTECT_UI_FORBIDDEN);
    }

    public static byte[] unprotect(byte[] data) {
        requireWindows();
        return Crypt32Util.cryptUnprotectData(data, CRYPTPROTECT_UI_FORBIDDEN);
    }

    private static void requireWindows() {
        if (!Platform.isWindows()) throw new UnsupportedOperationException("Windows DPAPI is unavailable");
    }
}
