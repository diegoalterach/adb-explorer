package com.diego.adbexplorer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Único punto de la app que ejecuta el proceso adb. */
final class AdbService {

    record Result(int exitCode, String output) {}

    private final Path adb;
    private volatile Process transfer;

    AdbService(Path adb) {
        this.adb = adb;
    }

    Path path() {
        return adb;
    }

    void pair(String address, String code) throws IOException, InterruptedException {
        Result result = run(30, "pair", address, code);
        if (!result.output().contains("Successfully paired")) {
            throw new IOException("No se pudo emparejar.\n" + result.output()
                    + "\nRevisá el puerto y el código: cambian cada vez que se abre esa pantalla.");
        }
    }

    /** adb connect devuelve código 0 aunque falle, por eso se verifica el estado. */
    void connect(String serial) throws IOException, InterruptedException {
        Result connect = run(20, "connect", serial);
        Result state = run(10, "-s", serial, "get-state");
        if (state.exitCode() == 0 && state.output().trim().endsWith("device")) {
            return;
        }
        String detail = connect.output() + "\n" + state.output();
        if (detail.contains("unauthorized") || detail.contains("authenticate")) {
            throw new IOException("El dispositivo no autorizó esta computadora.\n"
                    + "Aceptá el cartel de depuración en la TV y volvé a conectar.");
        }
        run(10, "disconnect", serial);
        throw new IOException("No se pudo conectar a " + serial + "\n" + detail.trim());
    }

    void disconnect(String serial) throws IOException, InterruptedException {
        run(10, "disconnect", serial);
    }

    /** Ejecuta un comando en el dispositivo. El comando ya debe venir escapado. */
    Result shell(String serial, String command) throws IOException, InterruptedException {
        return run(60, "-s", serial, "shell", command);
    }

    void push(String serial, Path local, String remoteDir) throws IOException, InterruptedException {
        transfer("-s", serial, "push", local.toString(), remoteDir);
    }

    void pull(String serial, String remote, Path localDir) throws IOException, InterruptedException {
        transfer("-s", serial, "pull", remote, localDir.toString());
    }

    void cancelTransfer() {
        Process current = transfer;
        if (current != null) {
            current.destroy();
        }
    }

    /** Escapa un texto para el shell de Android usando comillas simples. */
    static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private void transfer(String... args) throws IOException, InterruptedException {
        Result result = execute(0, true, args);
        if (result.exitCode() != 0) {
            throw new IOException("Falló la copia:\n" + tail(result.output()));
        }
    }

    private Result run(int timeoutSeconds, String... args) throws IOException, InterruptedException {
        return execute(timeoutSeconds, false, args);
    }

    private Result execute(int timeoutSeconds, boolean cancellable, String... args)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add(adb.toString());
        command.addAll(Arrays.asList(args));

        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        if (cancellable) {
            transfer = process;
        }
        process.getOutputStream().close();
        CompletableFuture<String> output = CompletableFuture.supplyAsync(() -> read(process.getInputStream()));
        try {
            if (timeoutSeconds > 0 && !process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("adb no respondió en " + timeoutSeconds + " segundos.");
            }
            int exitCode = process.waitFor();
            return new Result(exitCode, output.join().trim());
        } finally {
            if (cancellable) {
                transfer = null;
            }
        }
    }

    private static String read(InputStream stream) {
        try (stream) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static String tail(String text) {
        return text.length() > 600 ? "..." + text.substring(text.length() - 600) : text;
    }
}
