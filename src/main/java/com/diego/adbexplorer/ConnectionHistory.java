package com.diego.adbexplorer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Últimas conexiones exitosas (ip:puerto), la más reciente primero. */
final class ConnectionHistory {

    private static final int MAX = 10;
    private final Path file = AppDirs.home().resolve("history.txt");

    List<String> load() {
        try {
            return Files.exists(file)
                    ? new ArrayList<>(Files.readAllLines(file).stream().filter(l -> l.contains(":")).toList())
                    : new ArrayList<>();
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    void add(String address) {
        List<String> entries = load();
        entries.remove(address);
        entries.add(0, address);
        save(entries.subList(0, Math.min(MAX, entries.size())));
    }

    void clear() {
        save(List.of());
    }

    private void save(List<String> entries) {
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, entries);
        } catch (IOException e) {
            System.err.println("No se pudo guardar el historial: " + e.getMessage());
        }
    }
}
