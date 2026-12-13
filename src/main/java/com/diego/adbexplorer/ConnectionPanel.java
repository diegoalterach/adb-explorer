package com.diego.adbexplorer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.CardLayout;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Barra superior: emparejar, conectar y estado conectado (una "tarjeta" por paso). */
final class ConnectionPanel extends JPanel {

    private static final String PAIR = "pair";
    private static final String CONNECT = "connect";
    private static final String CONNECTED = "connected";
    private static final String HISTORY_TITLE = "Historial...";

    private final AdbService adb;
    private final ConnectionHistory history = new ConnectionHistory();
    private final CardLayout cards = new CardLayout();

    private final JTextField pairIp = new JTextField(13);
    private final JTextField pairPort = new JTextField(6);
    private final JTextField connectIp = new JTextField(13);
    private final JTextField connectPort = new JTextField("5555", 6);
    private final JComboBox<String> recent = new JComboBox<>();
    private final JLabel connectedLabel = new JLabel();

    private final Consumer<String> onConnected;
    private final Runnable onDisconnected;
    private String serial;

    ConnectionPanel(AdbService adb, Consumer<String> onConnected, Runnable onDisconnected) {
        this.adb = adb;
        this.onConnected = onConnected;
        this.onDisconnected = onDisconnected;
        setLayout(cards);
        add(pairCard(), PAIR);
        add(connectCard(), CONNECT);
        add(connectedCard(), CONNECTED);
        refreshHistory();
        // Si ya hay historial, lo normal es que el equipo ya esté emparejado.
        cards.show(this, history.load().isEmpty() ? PAIR : CONNECT);
    }

    private JPanel pairCard() {
        JButton pair = new JButton("Emparejar");
        JButton skip = new JButton("Ya está emparejado / no hace falta ›");
        pair.addActionListener(e -> pair(pair));
        pairPort.addActionListener(e -> pair(pair));
        skip.addActionListener(e -> cards.show(this, CONNECT));
        return card("1. Emparejar", new JLabel("IP:"), pairIp, new JLabel("Puerto:"), pairPort, pair, skip);
    }

    private JPanel connectCard() {
        JButton connect = new JButton("Conectar");
        JButton clear = new JButton("Borrar historial");
        JButton back = new JButton("‹ Emparejar");
        connect.addActionListener(e -> connect(connect));
        connectPort.addActionListener(e -> connect(connect));
        back.addActionListener(e -> cards.show(this, PAIR));
        clear.addActionListener(e -> {
            history.clear();
            refreshHistory();
        });
        recent.addActionListener(e -> {
            if (recent.getSelectedIndex() > 0) {
                String[] parts = ((String) recent.getSelectedItem()).split(":", 2);
                connectIp.setText(parts[0]);
                connectPort.setText(parts[1]);
            }
        });
        return card("2. Conectar", new JLabel("IP:"), connectIp, new JLabel("Puerto:"), connectPort,
                connect, recent, clear, back);
    }

    private JPanel connectedCard() {
        JButton disconnect = new JButton("Desconectar");
        disconnect.addActionListener(e -> {
            String current = serial;
            run(disconnect, () -> {
                adb.disconnect(current);
                return null;
            }, () -> {
                cards.show(this, CONNECT);
                onDisconnected.run();
            });
        });
        return card("Conectado", connectedLabel, disconnect);
    }

    private void pair(JButton button) {
        String address = address(pairIp, pairPort);
        if (address == null) {
            return;
        }
        String code = JOptionPane.showInputDialog(this,
                "Ingresá el código de 6 dígitos que muestra la TV:", "Código de emparejamiento",
                JOptionPane.QUESTION_MESSAGE);
        if (code == null) {
            return;
        }
        if (!code.trim().matches("\\d{6}")) {
            App.showError(this, new IllegalArgumentException("El código son 6 dígitos."));
            return;
        }
        run(button, () -> {
            adb.pair(address, code.trim());
            return null;
        }, () -> {
            connectIp.setText(pairIp.getText().trim());
            connectPort.setText("");
            cards.show(this, CONNECT);
            JOptionPane.showMessageDialog(this, "Emparejado.\nAhora poné el puerto de conexión: es el de la pantalla "
                    + "principal de Depuración inalámbrica,\ndistinto al que usaste para emparejar.");
            connectPort.requestFocusInWindow();
        });
    }

    private void connect(JButton button) {
        String address = address(connectIp, connectPort);
        if (address == null) {
            return;
        }
        run(button, () -> {
            adb.connect(address);
            return null;
        }, () -> {
            serial = address;
            history.add(address);
            refreshHistory();
            connectedLabel.setText(address);
            cards.show(this, CONNECTED);
            onConnected.accept(address);
        });
    }

    private String address(JTextField ip, JTextField port) {
        String host = ip.getText().trim();
        String number = port.getText().trim();
        if (!host.matches("[A-Za-z0-9][A-Za-z0-9.\\-]*") || !number.matches("\\d{1,5}")
                || Integer.parseInt(number) < 1 || Integer.parseInt(number) > 65535) {
            App.showError(this, new IllegalArgumentException("Revisá la IP y el puerto."));
            return null;
        }
        return host + ":" + number;
    }

    private void refreshHistory() {
        recent.removeAllItems();
        recent.addItem(HISTORY_TITLE);
        history.load().forEach(recent::addItem);
        if (recent.getItemCount() > 1 && connectIp.getText().isBlank()) {
            recent.setSelectedIndex(1);
            String[] parts = recent.getItemAt(1).split(":", 2);
            connectIp.setText(parts[0]);
            connectPort.setText(parts[1]);
        }
    }

    private void run(JButton button, Callable<Void> task, Runnable onSuccess) {
        button.setEnabled(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                button.setEnabled(true);
                setCursor(Cursor.getDefaultCursor());
                try {
                    get();
                    onSuccess.run();
                } catch (Exception e) {
                    App.showError(ConnectionPanel.this, e);
                }
            }
        }.execute();
    }

    private static JPanel card(String title, JComponent... components) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        panel.setBorder(BorderFactory.createTitledBorder(title));
        for (JComponent component : components) {
            panel.add(component);
        }
        return panel;
    }
}
