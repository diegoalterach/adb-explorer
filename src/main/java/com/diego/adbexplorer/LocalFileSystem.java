package com.diego.adbexplorer;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

final class LocalFileSystem implements FileSystemPort {

    @Override
    public List<FileEntry> list(String dir) throws IOException {
        List<FileEntry> entries = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(Path.of(dir))) {
            for (Path path : stream) {
                try {
                    BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class);
                    entries.add(new FileEntry(path.getFileName().toString(), attrs.isDirectory(),
                            attrs.size(), attrs.lastModifiedTime().toMillis()));
                } catch (IOException ignored) {
                    // links rotos o archivos sin permiso: se omiten
                }
            }
        }
        entries.sort(FileEntry.FOLDERS_FIRST);
        return entries;
    }

    @Override
    public String parent(String dir) {
        Path parent = Path.of(dir).toAbsolutePath().getParent();
        return parent != null ? parent.toString() : dir;
    }

    @Override
    public String resolve(String dir, String name) {
        return Path.of(dir).resolve(name).toString();
    }
}
