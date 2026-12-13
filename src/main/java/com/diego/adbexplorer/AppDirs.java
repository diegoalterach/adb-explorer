package com.diego.adbexplorer;

import java.nio.file.Path;

/** Carpeta propia de la app: historial y, si hace falta, platform-tools. */
final class AppDirs {

    static Path home() {
        String override = System.getProperty("adbexplorer.home");
        return override != null
                ? Path.of(override)
                : Path.of(System.getProperty("user.home"), ".adbexplorer");
    }

    static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().startsWith("windows");
    }

    static boolean isMac() {
        return System.getProperty("os.name").toLowerCase().startsWith("mac");
    }
}
