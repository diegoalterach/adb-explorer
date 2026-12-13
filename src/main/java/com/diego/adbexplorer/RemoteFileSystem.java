package com.diego.adbexplorer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class RemoteFileSystem implements FileSystemPort {

    /** Carpetas que nunca se permiten borrar. */
    private static final Set<String> PROTECTED = Set.of(
            "/", "/sdcard", "/storage", "/storage/emulated", "/storage/emulated/0",
            "/storage/self", "/data", "/system", "/vendor");

    private final AdbService adb;
    private final String serial;

    RemoteFileSystem(AdbService adb, String serial) {
        this.adb = adb;
        this.serial = serial;
    }

    @Override
    public List<FileEntry> list(String dir) throws IOException, InterruptedException {
        AdbService.Result result = adb.shell(serial, "cd " + AdbService.quote(dir)
                + " && find . -mindepth 1 -maxdepth 1 -exec stat -L -c '%F|%s|%Y|%n' {} +");

        List<FileEntry> entries = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            String[] parts = line.split("\\|", 4);
            if (parts.length == 4 && parts[3].startsWith("./")) {
                entries.add(new FileEntry(parts[3].substring(2), parts[0].equals("directory"),
                        Long.parseLong(parts[1]), Long.parseLong(parts[2]) * 1000));
            }
        }
        // Algunos archivos sin permiso hacen fallar stat: se muestra lo que sí se pudo leer.
        if (result.exitCode() != 0 && entries.isEmpty()) {
            throw new IOException("No se puede abrir " + dir + "\n" + result.output());
        }
        entries.sort(FileEntry.FOLDERS_FIRST);
        return entries;
    }

    void delete(String path) throws IOException, InterruptedException {
        String normalized = path.replaceAll("/+", "/").replaceAll("(?<=.)/$", "");
        if (PROTECTED.contains(normalized) || normalized.matches(".*/\\.\\.?(/.*)?")) {
            throw new IOException("Por seguridad no se permite borrar " + path);
        }
        check(adb.shell(serial, "rm -rf -- " + AdbService.quote(normalized)), "No se pudo borrar " + path);
    }

    void createFolder(String dir, String name) throws IOException, InterruptedException {
        if (name.contains("/") || name.equals(".") || name.equals("..")) {
            throw new IOException("Nombre de carpeta inválido: " + name);
        }
        check(adb.shell(serial, "mkdir -- " + AdbService.quote(resolve(dir, name))),
                "No se pudo crear la carpeta");
    }

    @Override
    public String parent(String dir) {
        String trimmed = dir.replaceAll("(?<=.)/+$", "");
        int slash = trimmed.lastIndexOf('/');
        return slash <= 0 ? "/" : trimmed.substring(0, slash);
    }

    @Override
    public String resolve(String dir, String name) {
        return dir.endsWith("/") ? dir + name : dir + "/" + name;
    }

    private static void check(AdbService.Result result, String message) throws IOException {
        if (result.exitCode() != 0) {
            throw new IOException(message + "\n" + result.output());
        }
    }
}
