package com.diego.adbexplorer;

import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JProgressBar;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.io.IOException;
import java.io.InputStream;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Descarga las platform-tools oficiales de Google dentro de la carpeta de la app.
 * No requiere permisos de administrador y no toca el PATH del sistema.
 */
final class AdbInstaller {

    private static final String BASE_URL = System.getProperty(
            "adbexplorer.downloadUrl", "https://dl.google.com/android/repository/");

    static void offerInstall(Consumer<Path> onReady) {
        boolean linuxArm = !AppDirs.isWindows() && !AppDirs.isMac()
                && System.getProperty("os.arch").matches("aarch64|arm.*");

        String download = "Descargar e instalar";
        String choose = "Ya lo tengo, buscarlo";
        String exit = "Salir";
        Object[] options = linuxArm ? new Object[]{choose, exit} : new Object[]{download, choose, exit};

        String message = linuxArm
                ? "No se encontró adb.\nGoogle no publica binarios para Linux ARM. Instalalo con:\n\n"
                  + "  sudo apt install adb      (Debian, Ubuntu, Raspberry Pi OS)\n\n"
                  + "y volvé a abrir la aplicación."
                : "No se encontró adb en esta computadora.\n\n"
                  + "Puedo descargar las platform-tools oficiales de Google en:\n" + AppDirs.home()
                  + "\n\nAl descargarlas aceptás los términos de licencia del Android SDK.";

        int answer = JOptionPane.showOptionDialog(null, message, "ADB no encontrado",
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        Object selected = answer >= 0 ? options[answer] : exit;

        if (download.equals(selected)) {
            download(onReady);
        } else if (choose.equals(selected)) {
            chooseManually(onReady);
        }
    }

    private static void chooseManually(Consumer<Path> onReady) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Seleccioná el ejecutable " + AdbLocator.executableName());
        if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path adb = chooser.getSelectedFile().toPath();
        if (AdbLocator.works(adb)) {
            onReady.accept(adb);
        } else {
            App.showError(null, new IOException("Ese archivo no parece ser un adb que funcione."));
            offerInstall(onReady);
        }
    }

    private static void download(Consumer<Path> onReady) {
        JDialog dialog = new JDialog((java.awt.Frame) null, "Instalando ADB", false);
        JProgressBar bar = new JProgressBar();
        bar.setIndeterminate(true);
        dialog.setLayout(new BorderLayout(10, 10));
        dialog.add(new JLabel("  Descargando platform-tools...  "), BorderLayout.NORTH);
        dialog.add(bar, BorderLayout.CENTER);
        dialog.setSize(360, 100);
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);

        new SwingWorker<Path, Void>() {
            @Override
            protected Path doInBackground() throws Exception {
                return install();
            }

            @Override
            protected void done() {
                dialog.dispose();
                try {
                    onReady.accept(get());
                } catch (Exception e) {
                    App.showError(null, e);
                    offerInstall(onReady);
                }
            }
        }.execute();
    }

    static Path install() throws IOException, InterruptedException {
        String os = AppDirs.isWindows() ? "windows" : AppDirs.isMac() ? "darwin" : "linux";
        URI uri = URI.create(BASE_URL + "platform-tools-latest-" + os + ".zip");

        Files.createDirectories(AppDirs.home());
        Path zip = Files.createTempFile(AppDirs.home(), "platform-tools", ".zip");
        try {
            HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .proxy(ProxySelector.getDefault())
                    .build();
            HttpResponse<InputStream> response = client.send(
                    HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() != 200) {
                    throw new IOException("La descarga falló (HTTP " + response.statusCode() + "): " + uri);
                }
                Files.copy(body, zip, StandardCopyOption.REPLACE_EXISTING);
            }
            unzip(zip, AppDirs.home());
        } finally {
            Files.deleteIfExists(zip);
        }

        Path adb = AdbLocator.bundledAdb();
        adb.toFile().setExecutable(true); // el zip no conserva los permisos al extraer con Java
        if (!AdbLocator.works(adb)) {
            throw new IOException("Se descargó, pero adb no se pudo ejecutar: " + adb);
        }
        return adb;
    }

    private static void unzip(Path zip, Path target) throws IOException {
        Path root = target.toAbsolutePath().normalize();
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                Path out = root.resolve(entry.getName()).normalize();
                if (!out.startsWith(root)) {
                    throw new IOException("Zip inválido: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
