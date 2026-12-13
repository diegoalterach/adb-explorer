package com.diego.adbexplorer;

import java.util.List;

/** Lo que un panel explorador necesita, sea disco local o dispositivo. */
interface FileSystemPort {

    List<FileEntry> list(String dir) throws Exception;

    /** Carpeta padre, o la misma si ya es la raíz. */
    String parent(String dir);

    String resolve(String dir, String name);
}
