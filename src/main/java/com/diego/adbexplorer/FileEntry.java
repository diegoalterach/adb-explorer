package com.diego.adbexplorer;

import java.util.Comparator;

record FileEntry(String name, boolean directory, long size, long modifiedMillis) {

    static final Comparator<FileEntry> FOLDERS_FIRST = Comparator
            .comparing((FileEntry e) -> !e.directory())
            .thenComparing(FileEntry::name, String.CASE_INSENSITIVE_ORDER);
}
