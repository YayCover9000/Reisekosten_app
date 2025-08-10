import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class TravelCostPlannerGUI extends JFrame {

    static class CostItem {
        String name;
        double amount;
        boolean perDay;

        public CostItem(String name, double amount, boolean perDay) {
            this.name = name;
            this.amount = amount;
            this.perDay = perDay;
        }

        public double totalForDays(int days) {
            return perDay ? amount * days : amount;
        }

        @Override
        public String toString() {
            return name + " - " + String.format("%.2f", amount) + (perDay ? " €/Tag" : " fix");
        }
    }

    static class Option {
        String name;
        Date start;
        Date end;
        List<CostItem> items = new ArrayList<>();

        public Option(String name, Date start, Date end) {
            this.name = name;
            this.start = start;
            this.end = end;
        }

        public int getDays() {
            long diff = end.getTime() - start.getTime();
            long days = TimeUnit.MILLISECONDS.toDays(diff);
            return (int) Math.max(1, days);
        }

        public double getTotal() {
            int days = getDays();
            double sum = 0;
            for (CostItem c : items) sum += c.totalForDays(days);
            return sum;
        }

        @Override
        public String toString() {
            DateFormat df = new SimpleDateFormat("dd.MM.yyyy");
            return name + " | " + df.format(start) + " - " + df.format(end) + " | Tage: " + getDays() + " | Gesamt: €" + String.format("%.2f", getTotal());
        }
    }

    private final DefaultTableModel tableModel;
    private final JTable table;
    private final java.util.List<Option> options = new ArrayList<>();
    private final JLabel lblBest = new JLabel("Beste Option: -");
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd.MM.yyyy");

    public TravelCostPlannerGUI() {
        super("Reisekosten-Planer (GUI)");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(900, 600);
        setLocationRelativeTo(null);

        tableModel = new DefaultTableModel(new Object[]{"Name", "Start", "Ende", "Tage", "Gesamt (€)"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
        table = new JTable(tableModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane sc = new JScrollPane(table);

        JButton btnAdd = new JButton("Neue Option");
        JButton btnEdit = new JButton("Bearbeiten");
        JButton btnDelete = new JButton("Löschen");
        JButton btnBest = new JButton("Beste Option finden");
        JButton btnExport = new JButton("CSV exportieren");

        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topPanel.add(btnAdd);
        topPanel.add(btnEdit);
        topPanel.add(btnDelete);
        topPanel.add(btnBest);
        topPanel.add(btnExport);
        topPanel.add(lblBest);

        add(topPanel, BorderLayout.NORTH);
        add(sc, BorderLayout.CENTER);

        btnAdd.addActionListener(e -> addOptionDialog());
        btnEdit.addActionListener(e -> editSelectedOption());
        btnDelete.addActionListener(e -> deleteSelectedOption());
        btnBest.addActionListener(e -> findAndHighlightBest());
        btnExport.addActionListener(e -> exportCSVDialog());

        table.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent evt) {
                if (evt.getClickCount() == 2) editSelectedOption();
            }
        });

        refreshTable();
    }

    private void addOptionDialog() {
        OptionEditorDialog dlg = new OptionEditorDialog(this, null);
        dlg.setVisible(true);
        Option created = dlg.getResult();
        if (created != null) {
            options.add(created);
            refreshTable();
        }
    }

    private void editSelectedOption() {
        int sel = table.getSelectedRow();
        if (sel < 0) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst eine Option auswählen.", "Kein Eintrag", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Option opt = options.get(sel);
        OptionEditorDialog dlg = new OptionEditorDialog(this, opt);
        dlg.setVisible(true);
        Option edited = dlg.getResult();
        if (edited != null) {
            options.set(sel, edited);
            refreshTable();
        }
    }

    private void deleteSelectedOption() {
        int sel = table.getSelectedRow();
        if (sel < 0) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst eine Option auswählen.", "Kein Eintrag", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this, "Option löschen?", "Bestätigen", JOptionPane.YES_NO_OPTION);
        if (confirm == JOptionPane.YES_OPTION) {
            options.remove(sel);
            refreshTable();
        }
    }

    private void findAndHighlightBest() {
        if (options.isEmpty()) {
            lblBest.setText("Beste Option: -");
            return;
        }
        int bestIdx = 0;
        double bestCost = options.get(0).getTotal();
        for (int i = 1; i < options.size(); i++) {
            double c = options.get(i).getTotal();
            if (c < bestCost) {
                bestCost = c;
                bestIdx = i;
            }
        }
        table.getSelectionModel().setSelectionInterval(bestIdx, bestIdx);
        lblBest.setText(String.format("Beste Option: %s (€%.2f)", options.get(bestIdx).name, bestCost));
        table.scrollRectToVisible(table.getCellRect(bestIdx, 0, true));
    }

    private void exportCSVDialog() {
        if (options.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Keine Optionen vorhanden.", "Export", JOptionPane.WARNING_MESSAGE);
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("reisen_detailliert.csv"));
        int ret = chooser.showSaveDialog(this);
        if (ret == JFileChooser.APPROVE_OPTION) {
            File f = chooser.getSelectedFile();
            exportDetailedCSV(f);
        }
    }

    private void exportDetailedCSV(File outFile) {
        LinkedHashSet<String> allNames = new LinkedHashSet<>();
        for (Option o : options) {
            for (CostItem ci : o.items) allNames.add(ci.name);
        }

        try (FileWriter fw = new FileWriter(outFile)) {
            fw.write("Name;Start;Ende;Tage");
            for (String n : allNames) fw.write(";" + escapeCsv(n + " (fix)") + ";" + escapeCsv(n + " (pro Tag)"));
            fw.write(";Gesamt\n");

            DateFormat df = new SimpleDateFormat("dd.MM.yyyy");
            for (Option o : options) {
                fw.write(escapeCsv(o.name) + ";" + df.format(o.start) + ";" + df.format(o.end) + ";" + o.getDays());
                Map<String, Double> fixMap = new HashMap<>();
                Map<String, Double> perDayMap = new HashMap<>();
                for (CostItem ci : o.items) {
                    if (ci.perDay) perDayMap.put(ci.name, ci.amount);
                    else fixMap.put(ci.name, ci.amount);
                }
                for (String n : allNames) {
                    Double fix = fixMap.get(n);
                    Double pd = perDayMap.get(n);
                    fw.write(";" + (fix != null ? String.format("%.2f", fix) : ""));
                    fw.write(";" + (pd != null ? String.format("%.2f", pd) : ""));
                }
                fw.write(";" + String.format("%.2f", o.getTotal()) + "\n");
            }

            JOptionPane.showMessageDialog(this, "CSV erfolgreich exportiert nach:\n" + outFile.getAbsolutePath(), "Export", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "Fehler beim Export: " + ex.getMessage(), "Fehler", JOptionPane.ERROR_MESSAGE);
        }
    }

    private String escapeCsv(String s) {
        if (s.contains(";") || s.contains("\"") || s.contains("\n")) {
            s = s.replace("\"", "\"\"");
            return "\"" + s + "\"";
        }
        return s;
    }

    private void refreshTable() {
        tableModel.setRowCount(0);
        DateFormat df = new SimpleDateFormat("dd.MM.yyyy");
        for (Option o : options) {
            tableModel.addRow(new Object[]{o.name, df.format(o.start), df.format(o.end), o.getDays(), String.format("%.2f", o.getTotal())});
        }
        lblBest.setText("Beste Option: -");
    }

    private class OptionEditorDialog extends JDialog {
        private Option result = null;

        private final JTextField tfName = new JTextField(30);
        private final JTextField tfStart = new JTextField(10);
        private final JTextField tfEnd = new JTextField(10);

        private final DefaultListModel<CostItem> costListModel = new DefaultListModel<>();
        private final JList<CostItem> costList = new JList<>(costListModel);

        OptionEditorDialog(Frame owner, Option existing) {
            super(owner, true);
            setTitle(existing == null ? "Neue Option" : "Option bearbeiten");
            setLayout(new BorderLayout());
            setSize(600, 450);
            setLocationRelativeTo(owner);

            JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
            top.add(new JLabel("Name:"));
            top.add(tfName);
            top.add(new JLabel("Start (dd.MM.yyyy):"));
            top.add(tfStart);
            top.add(new JLabel("Ende (dd.MM.yyyy):"));
            top.add(tfEnd);

            add(top, BorderLayout.NORTH);

            JPanel center = new JPanel(new BorderLayout());
            center.setBorder(BorderFactory.createTitledBorder("Kostenposten"));
            costList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            center.add(new JScrollPane(costList), BorderLayout.CENTER);

            JPanel costButtons = new JPanel(new FlowLayout(FlowLayout.LEFT));
            JButton btnAddCost = new JButton("Neuer Posten");
            JButton btnEditCost = new JButton("Bearbeiten");
            JButton btnDelCost = new JButton("Löschen");
            costButtons.add(btnAddCost);
            costButtons.add(btnEditCost);
            costButtons.add(btnDelCost);
            center.add(costButtons, BorderLayout.SOUTH);
            add(center, BorderLayout.CENTER);

            JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            JButton btnOK = new JButton("OK");
            JButton btnCancel = new JButton("Abbrechen");
            bottom.add(btnOK);
            bottom.add(btnCancel);
            add(bottom, BorderLayout.SOUTH);

            if (existing != null) {
                tfName.setText(existing.name);
                tfStart.setText(dateFormat.format(existing.start));
                tfEnd.setText(dateFormat.format(existing.end));
                existing.items.forEach(costListModel::addElement);
            }

            btnAddCost.addActionListener(e -> addCostItemDialog());
            btnEditCost.addActionListener(e -> editCostItemDialog());
            btnDelCost.addActionListener(e -> deleteCostItem());

            btnCancel.addActionListener(e -> {
                result = null;
                dispose();
            });

            btnOK.addActionListener(e -> {
                String name = tfName.getText().trim();
                String startS = tfStart.getText().trim();
                String endS = tfEnd.getText().trim();

                if (name.isEmpty() || startS.isEmpty() || endS.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "Name und Daten müssen ausgefüllt sein.", "Fehler", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                Date startDate;
                Date endDate;
                try {
                    startDate = dateFormat.parse(startS);
                    endDate = dateFormat.parse(endS);
                } catch (ParseException ex) {
                    JOptionPane.showMessageDialog(this, "Datum muss im Format dd.MM.yyyy sein.", "Fehler", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                if (!startDate.before(endDate) && !startDate.equals(endDate)) {
                    JOptionPane.showMessageDialog(this, "Startdatum muss vor oder gleich dem Enddatum sein.", "Fehler", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                Option opt = new Option(name, startDate, endDate);
                for (int i = 0; i < costListModel.size(); i++) {
                    opt.items.add(costListModel.getElementAt(i));
                }
                result = opt;
                dispose();
            });
        }

        private void addCostItemDialog() {
            CostItemEditorDialog dlg = new CostItemEditorDialog(this, null);
            dlg.setVisible(true);
            CostItem newItem = dlg.getResult();
            if (newItem != null) costListModel.addElement(newItem);
        }

        private void editCostItemDialog() {
            int sel = costList.getSelectedIndex();
            if (sel < 0) {
                JOptionPane.showMessageDialog(this, "Bitte einen Kostenposten auswählen.", "Keine Auswahl", JOptionPane.WARNING_MESSAGE);
                return;
            }
            CostItem ci = costListModel.getElementAt(sel);
            CostItemEditorDialog dlg = new CostItemEditorDialog(this, ci);
            dlg.setVisible(true);
            CostItem edited = dlg.getResult();
            if (edited != null) costListModel.setElementAt(edited, sel);
        }

        private void deleteCostItem() {
            int sel = costList.getSelectedIndex();
            if (sel < 0) {
                JOptionPane.showMessageDialog(this, "Bitte einen Kostenposten auswählen.", "Keine Auswahl", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int confirm = JOptionPane.showConfirmDialog(this, "Kostenposten löschen?", "Bestätigen", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) costListModel.remove(sel);
        }

        public Option getResult() {
            return result;
        }
    }

    private class CostItemEditorDialog extends JDialog {
        private CostItem result = null;

        private final JTextField tfName = new JTextField(25);
        private final JTextField tfAmount = new JTextField(10);
        private final JCheckBox cbPerDay = new JCheckBox("pro Tag");

        CostItemEditorDialog(Dialog owner, CostItem existing) {
            super(owner, true);
            setTitle(existing == null ? "Neuer Kostenposten" : "Kostenposten bearbeiten");
            setLayout(new BorderLayout());
            setSize(400, 180);
            setLocationRelativeTo(owner);

            JPanel form = new JPanel(new GridBagLayout());
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(5,5,5,5);
            gbc.anchor = GridBagConstraints.WEST;

            gbc.gridx = 0; gbc.gridy = 0;
            form.add(new JLabel("Name:"), gbc);
            gbc.gridx = 1;
            form.add(tfName, gbc);

            gbc.gridx = 0; gbc.gridy = 1;
            form.add(new JLabel("Betrag (€):"), gbc);
            gbc.gridx = 1;
            form.add(tfAmount, gbc);

            gbc.gridx = 1; gbc.gridy = 2;
            form.add(cbPerDay, gbc);

            add(form, BorderLayout.CENTER);

            JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            JButton btnOK = new JButton("OK");
            JButton btnCancel = new JButton("Abbrechen");
            bottom.add(btnOK);
            bottom.add(btnCancel);
            add(bottom, BorderLayout.SOUTH);

            if (existing != null) {
                tfName.setText(existing.name);
                tfAmount.setText(String.format("%.2f", existing.amount));
                cbPerDay.setSelected(existing.perDay);
            }

            btnCancel.addActionListener(e -> {
                result = null;
                dispose();
            });

            btnOK.addActionListener(e -> {
                String name = tfName.getText().trim();
                String amountS = tfAmount.getText().trim();
                if (name.isEmpty() || amountS.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "Name und Betrag müssen ausgefüllt sein.", "Fehler", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                double amount;
                try {
                    amount = Double.parseDouble(amountS.replace(",", "."));
                    if (amount < 0) throw new NumberFormatException();
                } catch (NumberFormatException ex) {
                    JOptionPane.showMessageDialog(this, "Betrag muss eine positive Zahl sein.", "Fehler", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                result = new CostItem(name, amount, cbPerDay.isSelected());
                dispose();
            });
        }

        public CostItem getResult() {
            return result;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            TravelCostPlannerGUI gui = new TravelCostPlannerGUI();
            gui.setVisible(true);
        });
    }
}
