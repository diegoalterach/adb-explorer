package com.diego.adbexplorer;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class App {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // si falla, queda el look and feel por defecto
            }
            AdbLocator.find().ifPresentOrElse(
                    adb -> new MainFrame(new AdbService(adb)).setVisible(true),
                    () -> AdbInstaller.offerInstall(
                            adb -> new MainFrame(new AdbService(adb)).setVisible(true)));
        });
    }

    static void showError(java.awt.Component parent, Throwable error) {
        Throwable cause = error;
        while (cause instanceof java.util.concurrent.ExecutionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage() != null ? cause.getMessage() : cause.toString();
        JOptionPane.showMessageDialog(parent, message, "Error", JOptionPane.ERROR_MESSAGE);
    }
}
