package studio.topt.webserver.util;

import java.io.File;
import java.io.IOException;

/** Starts an Android root shell using an absolute executable path. */
public final class RootShell {
    private static final String[] SU_PATHS = {
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/vendor/bin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/su"
    };

    private RootShell() {}

    public static Process start(String command) throws IOException {
        if (command == null || command.trim().isEmpty()
                || command.indexOf('\0') >= 0) {
            throw new IOException("Invalid root command");
        }
        IOException lastFailure = null;
        for (String path : SU_PATHS) {
            File executable = new File(path);
            if (!executable.isFile() || !executable.canExecute()) {
                continue;
            }
            try {
                return new ProcessBuilder(path, "-c", command).start();
            } catch (IOException failure) {
                lastFailure = failure;
            }
        }
        throw new IOException("Root manager executable was not found in standard Android locations", lastFailure);
    }
}
