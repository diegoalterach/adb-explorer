package com.diego.adbexplorer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.util.List;

final class MainFrame extends JFrame {

    private final AdbService adb;
    private final FilePanel local = new FilePanel("Mi computadora", localRoots());
    private final FilePanel remote = new FilePanel("Dispositivo",
            "/sdcard", "/sdcard/Download", "/sdcard/Movies", "/storage");
    private final ConnectionPanel connection;

    private final JButton copy = new JButton("Copiar →");
    private final JButton cancel = new JButton("Cancelar");
    private final JButton delete = new JButton("Borrar");
    private final JButton newFolder = new JButton("Nueva carpeta");
    private final JLabel status = new JLabel(" ");
    private final JProgressBar progress = new JProgressBar();

    private String serial;
    private boolean toRemote = true;
    private boolean busy;
    private volatile boolean cancelled;
    private boolean syncingSelection;

    MainFrame(AdbService adb) {
        super("ADB Explorer");
        this.adb = adb;
        this.connection = new ConnectionPanel(adb, this::connected, this::disconnected);

        JPanel middle = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(4, 4, 4, 4);
        middle.add(copy, c);
        middle.add(cancel, c);

        JPanel explorers = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.BOTH;
        g.weighty = 1;
        g.weightx = 1;
        local.setPreferredSize(new Dimension(450, 500));
        remote.setPreferredSize(new Dimension(450, 500));
        explorers.add(local, g);
        g.weightx = 0;
        explorers.add(middle, g);
        g.weightx = 1;
        explorers.add(remote, g);

        remote.buttonBar().add(newFolder);
        remote.buttonBar().add(delete);
        local.buttonBar().add(new JLabel(" "));
        local.buttonBar().setPreferredSize(remote.buttonBar().getPreferredSize());

        JPanel bottom = new JPanel(new BorderLayout(8, 0));
        bottom.setBorder(BorderFactory.createEmptyBorder(4, 8, 6, 8));
        bottom.add(status, BorderLayout.CENTER);
        bottom.add(progress, BorderLayout.EAST);
        progress.setVisible(false);

        add(connection, BorderLayout.NORTH);
        add(explorers, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        local.onSelection(() -> selectionChanged(local));
        remote.onSelection(() -> selectionChanged(remote));
        copy.addActionListener(e -> copy());
        cancel.addActionListener(e -> {
            cancelled = true;
            adb.cancelTransfer();
        });
        delete.addActionListener(e -> delete());
        newFolder.addActionListener(e -> createFolder());

        local.attach(new LocalFileSystem(), System.getProperty("user.home"));
        updateButtons();
        status.setText("adb: " + adb.path());

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(950, 550));
        pack();
        setLocationRelativeTo(null);
    }

    private static String[] localRoots() {
        java.io.File[] roots = java.io.File.listRoots();
        String[] result = new String[roots.length];
        for (int i = 0; i < roots.length; i++) {
            result[i] = roots[i].getPath();
        }
        return result;
    }

    private void connected(String serial) {
        this.serial = serial;
        remote.attach(new RemoteFileSystem(adb, serial), "/sdcard");
        status.setText("Conectado a " + serial);
        updateButtons();
    }

    private void disconnected() {
        serial = null;
        remote.detach();
        status.setText("Desconectado");
        updateButtons();
    }

    /** Solo un lado puede tener selección: eso define el sentido de la copia. */
    private void selectionChanged(FilePanel source) {
        if (syncingSelection) {
            return;
        }
        if (source.hasSelection()) {
            syncingSelection = true;
            (source == local ? remote : local).clearSelection();
            syncingSelection = false;
            toRemote = source == local;
        }
        updateButtons();
    }

    private void updateButtons() {
        boolean connected = serial != null;
        copy.setText(toRemote ? "Copiar →" : "← Copiar");
        copy.setEnabled(!busy && connected && (toRemote ? local : remote).hasSelection());
        delete.setEnabled(!busy && connected && remote.hasSelection());
        newFolder.setEnabled(!busy && connected);
        cancel.setVisible(busy);
    }

    private void copy() {
        FilePanel from = toRemote ? local : remote;
        FilePanel to = toRemote ? remote : local;
        List<FileEntry> files = from.selected();
        String sourceDir = from.currentDir();
        String targetDir = to.currentDir();
        FileSystemPort sourceFs = from.fileSystem();
        String device = serial;
        boolean upload = toRemote;

        long existing = files.stream().filter(f -> to.contains(f.name())).count();
        if (existing > 0 && !confirm(existing + " elemento(s) ya existen en el destino. ¿Reemplazar o combinar?")) {
            return;
        }

        cancelled = false;
        runTask("Copiando " + files.size() + " elemento(s)...", "Copia terminada", () -> {
            for (FileEntry file : files) {
                if (cancelled) {
                    break;
                }
                String source = sourceFs.resolve(sourceDir, file.name());
                if (upload) {
                    String destination = targetDir.endsWith("/") ? targetDir : targetDir + "/";
                    adb.push(device, Path.of(source), destination);
                } else {
                    adb.pull(device, source, Path.of(targetDir));
                }
            }
        });
    }

    private void delete() {
        List<FileEntry> files = remote.selected();
        String dir = remote.currentDir();
        RemoteFileSystem fs = (RemoteFileSystem) remote.fileSystem();

        String what = files.size() == 1
                ? (files.get(0).directory() ? "la carpeta \"" : "el archivo \"") + files.get(0).name() + "\""
                : files.size() + " elementos";
        String warning = files.stream().anyMatch(FileEntry::directory) ? "\nLas carpetas se borran con todo su contenido." : "";
        if (!confirm("¿Seguro que querés borrar " + what + " de " + dir + "?" + warning
                + "\nNo se puede deshacer.")) {
            return;
        }
        runTask("Borrando...", "Borrado", () -> {
            for (FileEntry file : files) {
                fs.delete(fs.resolve(dir, file.name()));
            }
        });
    }

    private void createFolder() {
        String dir = remote.currentDir();
        RemoteFileSystem fs = (RemoteFileSystem) remote.fileSystem();
        String name = JOptionPane.showInputDialog(this, "Nombre de la carpeta en " + dir + ":",
                "Nueva carpeta", JOptionPane.PLAIN_MESSAGE);
        if (name != null && !name.isBlank()) {
            runTask("Creando carpeta...", "Carpeta creada", () -> fs.createFolder(dir, name.trim()));
        }
    }

    private boolean confirm(String message) {
        Object[] options = {"Sí", "No"};
        return JOptionPane.showOptionDialog(this, message, "Confirmar", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[1]) == 0;
    }

    private interface Task {
        void run() throws Exception;
    }

    private void runTask(String running, String finished, Task task) {
        busy = true;
        status.setText(running);
        progress.setIndeterminate(true);
        progress.setVisible(true);
        updateButtons();
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                task.run();
                return null;
            }

            @Override
            protected void done() {
                busy = false;
                progress.setVisible(false);
                try {
                    get();
                    status.setText(cancelled ? "Copia cancelada (puede quedar un archivo incompleto)" : finished);
                } catch (Exception e) {
                    status.setText(cancelled ? "Copia cancelada (puede quedar un archivo incompleto)" : "Error");
                    if (!cancelled) {
                        App.showError(MainFrame.this, e);
                    }
                }
                cancelled = false;
                local.refresh();
                remote.refresh();
                updateButtons();
            }
        }.execute();
    }
}
