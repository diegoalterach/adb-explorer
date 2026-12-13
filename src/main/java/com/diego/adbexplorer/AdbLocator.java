package com.diego.adbexplorer;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** Busca un ejecutable de adb que realmente funcione. */
final class AdbLocator {

    static Optional<Path> find() {
        return candidates().stream().filter(AdbLocator::works).findFirst();
    }

    static String executableName() {
        return AppDirs.isWindows() ? "adb.exe" : "adb";
    }

    static Path bundledAdb() {
        return AppDirs.home().resolve("platform-tools").resolve(executableName());
    }

    private static List<Path> candidates() {
        String exe = executableName();
        List<Path> list = new ArrayList<>();

        String forced = System.getProperty("adb.path");
        if (forced != null) {
            list.add(Path.of(forced));
            return list;
        }

        String path = System.getenv("PATH");
        if (path != null) {
            for (String dir : path.split(File.pathSeparator)) {
                if (!dir.isBlank()) {
                    list.add(Path.of(dir.replace("\"", ""), exe));
                }
            }
        }
        for (String variable : new String[]{"ANDROID_HOME", "ANDROID_SDK_ROOT"}) {
            String sdk = System.getenv(variable);
            if (sdk != null && !sdk.isBlank()) {
                list.add(Path.of(sdk, "platform-tools", exe));
            }
        }
        String userHome = System.getProperty("user.home");
        list.add(Path.of(userHome, "Android", "Sdk", "platform-tools", exe));               // Linux
        list.add(Path.of(userHome, "Library", "Android", "sdk", "platform-tools", exe));    // macOS
        list.add(Path.of(userHome, "AppData", "Local", "Android", "Sdk", "platform-tools", exe)); // Windows
        list.add(Path.of("/opt/homebrew/bin", exe));
        list.add(Path.of("/usr/local/bin", exe));
        list.add(bundledAdb());
        return list;
    }

    static boolean works(Path adb) {
        if (!Files.isRegularFile(adb)) {
            return false;
        }
        try {
            Process process = new ProcessBuilder(adb.toString(), "version")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
