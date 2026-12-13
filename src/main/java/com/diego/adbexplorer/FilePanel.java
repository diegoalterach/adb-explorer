package com.diego.adbexplorer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Un explorador de archivos. No sabe si mira el disco local o la TV. */
final class FilePanel extends JPanel {

    private final Model model = new Model();
    private final JTable table = new JTable(model);
    private final JTextField pathField = new JTextField();
    private final JPanel buttons = new JPanel();
    private FileSystemPort fileSystem;
    private String currentDir;
    private int request;
    private Runnable onSelection = () -> {};

    FilePanel(String title, String... shortcuts) {
        super(new BorderLayout(4, 4));
        setBorder(BorderFactory.createTitledBorder(title));

        JButton up = new JButton("↑ Subir");
        JButton refresh = new JButton("Actualizar");
        up.addActionListener(e -> {
            if (fileSystem != null) {
                open(fileSystem.parent(currentDir));
            }
        });
        refresh.addActionListener(e -> refresh());
        pathField.addActionListener(e -> open(pathField.getText().trim()));

        JPanel navigation = new JPanel(new BorderLayout(4, 0));
        navigation.add(up, BorderLayout.WEST);
        navigation.add(pathField, BorderLayout.CENTER);
        navigation.add(refresh, BorderLayout.EAST);

        if (shortcuts.length > 1) {
            JComboBox<String> combo = new JComboBox<>(shortcuts);
            combo.addActionListener(e -> open((String) combo.getSelectedItem()));
            navigation.add(combo, BorderLayout.SOUTH);
        }

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setFillsViewportHeight(true);
        table.setShowGrid(false);
        table.setRowHeight(22);
        table.getColumnModel().getColumn(0).setPreferredWidth(260);
        table.getColumnModel().getColumn(1).setPreferredWidth(80);
        table.getColumnModel().getColumn(2).setPreferredWidth(130);
        table.getColumnModel().getColumn(0).setCellRenderer(new NameRenderer());
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onSelection.run();
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                if (e.getClickCount() == 2 && row >= 0 && model.entries.get(row).directory()) {
                    open(fileSystem.resolve(currentDir, model.entries.get(row).name()));
                }
            }
        });

        add(navigation, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
    }

    void attach(FileSystemPort fileSystem, String startDir) {
        this.fileSystem = fileSystem;
        this.currentDir = startDir;
        open(startDir);
    }

    void detach() {
        request++;
        fileSystem = null;
        currentDir = null;
        pathField.setText("");
        model.set(List.of());
        onSelection.run();
    }

    void refresh() {
        if (fileSystem != null) {
            open(currentDir);
        }
    }

    /** Lista en segundo plano; solo cambia de carpeta si el listado funcionó. */
    private void open(String dir) {
        FileSystemPort target = fileSystem;
        if (target == null || dir.isEmpty()) {
            return;
        }
        int id = ++request;
        table.setEnabled(false);
        new SwingWorker<List<FileEntry>, Void>() {
            @Override
            protected List<FileEntry> doInBackground() throws Exception {
                return target.list(dir);
            }

            @Override
            protected void done() {
                if (id != request) {
                    return; // llegó tarde: ya se pidió otra carpeta
                }
                table.setEnabled(true);
                try {
                    model.set(get());
                    currentDir = dir;
                } catch (Exception e) {
                    App.showError(FilePanel.this, e);
                }
                pathField.setText(currentDir);
                onSelection.run();
            }
        }.execute();
    }

    void onSelection(Runnable listener) {
        this.onSelection = listener;
    }

    JPanel buttonBar() {
        return buttons;
    }

    FileSystemPort fileSystem() {
        return fileSystem;
    }

    String currentDir() {
        return currentDir;
    }

    boolean hasSelection() {
        return table.getSelectedRowCount() > 0;
    }

    void clearSelection() {
        table.clearSelection();
    }

    List<FileEntry> selected() {
        List<FileEntry> result = new ArrayList<>();
        for (int row : table.getSelectedRows()) {
            result.add(model.entries.get(row));
        }
        return result;
    }

    boolean contains(String name) {
        return model.entries.stream().anyMatch(e -> e.name().equals(name));
    }

    private static final class Model extends AbstractTableModel {
        private static final String[] COLUMNS = {"Nombre", "Tamaño", "Modificado"};
        private final List<FileEntry> entries = new ArrayList<>();

        void set(List<FileEntry> items) {
            entries.clear();
            entries.addAll(items);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return entries.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column]; }

        @Override
        public Object getValueAt(int row, int column) {
            FileEntry entry = entries.get(row);
            return switch (column) {
                case 0 -> entry.name();
                case 1 -> entry.directory() ? "" : humanSize(entry.size());
                default -> new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(entry.modifiedMillis()));
            };
        }

        private static String humanSize(long bytes) {
            if (bytes < 1024) {
                return bytes + " B";
            }
            int unit = (int) (Math.log(bytes) / Math.log(1024));
            return String.format("%.1f %sB", bytes / Math.pow(1024, unit), "KMGTPE".charAt(unit - 1));
        }
    }

    private final class NameRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            super.getTableCellRendererComponent(t, value, selected, focus, row, column);
            boolean directory = model.entries.get(row).directory();
            setIcon(UIManager.getIcon(directory ? "FileView.directoryIcon" : "FileView.fileIcon"));
            return this;
        }
    }
}
