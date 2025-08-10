import java.io.FileWriter;
import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;

class CostItem {
    String name;
    double amount;
    boolean perDay; // true = pro Tag, false = fix

    public CostItem(String name, double amount, boolean perDay) {
        this.name = name;
        this.amount = amount;
        this.perDay = perDay;
    }

    public double getTotal(int days) {
        return perDay ? amount * days : amount;
    }

    @Override
    public String toString() {
        return name + ": " + amount + " €" + (perDay ? " pro Tag" : " fix");
    }
}

class Option {
    String name;
    Date startDate;
    Date endDate;
    List<CostItem> costItems = new ArrayList<>();

    public Option(String name, Date startDate, Date endDate) {
        this.name = name;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public int getDays() {
        long diffMillis = endDate.getTime() - startDate.getTime();
        return (int) Math.max(1, diffMillis / (1000 * 60 * 60 * 24));
    }

    public double getTotalCost() {
        int days = getDays();
        double total = 0;
        for (CostItem item : costItems) {
            total += item.getTotal(days);
        }
        return total;
    }

    @Override
    public String toString() {
        SimpleDateFormat df = new SimpleDateFormat("dd.MM.yyyy");
        StringBuilder sb = new StringBuilder();
        sb.append(name).append(" | ").append(df.format(startDate)).append(" - ").append(df.format(endDate))
                .append(" | Gesamt: €").append(String.format("%.2f", getTotalCost())).append("\n");
        for (CostItem item : costItems) {
            sb.append("  - ").append(item).append("\n");
        }
        return sb.toString();
    }

    public String toCSV() {
        SimpleDateFormat df = new SimpleDateFormat("dd.MM.yyyy");
        return name + ";" + df.format(startDate) + ";" + df.format(endDate) + ";" + getTotalCost();
    }
}

public class TravelCostPlanner {

    private static final Scanner scanner = new Scanner(System.in);
    private static final SimpleDateFormat dateFormat = new SimpleDateFormat("dd.MM.yyyy");

    public static void main(String[] args) {
        List<Option> options = new ArrayList<>();
        System.out.println("=== Flexibler Reisekosten-Planer ===");

        while (true) {
            System.out.println("\n1) Neue Option erstellen");
            System.out.println("2) Optionen anzeigen");
            System.out.println("3) Option bearbeiten");
            System.out.println("4) Beste Option finden");
            System.out.println("5) CSV-Export");
            System.out.println("6) Beenden");
            System.out.print("Auswahl: ");
            String choice = scanner.nextLine();

            switch (choice) {
                case "1" -> {
                    Option opt = createOption();
                    if (opt != null) options.add(opt);
                }
                case "2" -> showOptions(options);
                case "3" -> editOption(options);
                case "4" -> showBestOption(options);
                case "5" -> exportCSV(options);
                case "6" -> {
                    System.out.println("Programm beendet.");
                    return;
                }
                default -> System.out.println("Ungültige Eingabe.");
            }
        }
    }

    private static Option createOption() {
        try {
            System.out.print("Name der Option: ");
            String name = scanner.nextLine();

            System.out.print("Startdatum (dd.MM.yyyy): ");
            Date start = dateFormat.parse(scanner.nextLine());

            System.out.print("Enddatum (dd.MM.yyyy): ");
            Date end = dateFormat.parse(scanner.nextLine());

            Option opt = new Option(name, start, end);
            editCostItems(opt);
            return opt;

        } catch (ParseException e) {
            System.out.println("Datum ungültig.");
            return null;
        }
    }

    private static void showOptions(List<Option> options) {
        if (options.isEmpty()) {
            System.out.println("Keine Optionen vorhanden.");
            return;
        }
        for (int i = 0; i < options.size(); i++) {
            System.out.println((i + 1) + ") " + options.get(i));
        }
    }

    private static void editOption(List<Option> options) {
        if (options.isEmpty()) {
            System.out.println("Keine Optionen vorhanden.");
            return;
        }
        showOptions(options);
        System.out.print("Nummer der Option zum Bearbeiten: ");
        int idx = Integer.parseInt(scanner.nextLine()) - 1;
        if (idx < 0 || idx >= options.size()) {
            System.out.println("Ungültige Auswahl.");
            return;
        }
        Option opt = options.get(idx);

        System.out.println("Bearbeite Option: " + opt.name);
        System.out.print("Neuer Name (leer lassen für unverändert): ");
        String newName = scanner.nextLine();
        if (!newName.isEmpty()) opt.name = newName;

        System.out.print("Startdatum neu (leer lassen für unverändert): ");
        String startStr = scanner.nextLine();
        if (!startStr.isEmpty()) {
            try { opt.startDate = dateFormat.parse(startStr); } catch (ParseException ignored) {}
        }

        System.out.print("Enddatum neu (leer lassen für unverändert): ");
        String endStr = scanner.nextLine();
        if (!endStr.isEmpty()) {
            try { opt.endDate = dateFormat.parse(endStr); } catch (ParseException ignored) {}
        }

        editCostItems(opt);
    }

    private static void editCostItems(Option opt) {
        while (true) {
            System.out.println("\nKostenposten:");
            for (int i = 0; i < opt.costItems.size(); i++) {
                System.out.println((i + 1) + ") " + opt.costItems.get(i));
            }
            System.out.println("a) Neuer Posten");
            System.out.println("d) Posten löschen");
            System.out.println("x) Fertig");
            System.out.print("Auswahl: ");
            String choice = scanner.nextLine();

            switch (choice) {
                case "a" -> {
                    System.out.print("Name des Kostenpostens: ");
                    String itemName = scanner.nextLine();
                    System.out.print("Betrag: ");
                    double amount = Double.parseDouble(scanner.nextLine());
                    System.out.print("Pro Tag? (j/n): ");
                    boolean perDay = scanner.nextLine().equalsIgnoreCase("j");
                    opt.costItems.add(new CostItem(itemName, amount, perDay));
                }
                case "d" -> {
                    System.out.print("Nummer zu löschen: ");
                    int delIdx = Integer.parseInt(scanner.nextLine()) - 1;
                    if (delIdx >= 0 && delIdx < opt.costItems.size()) {
                        opt.costItems.remove(delIdx);
                    } else {
                        System.out.println("Ungültig.");
                    }
                }
                case "x" -> { return; }
                default -> System.out.println("Ungültig.");
            }
        }
    }

    private static void showBestOption(List<Option> options) {
        if (options.isEmpty()) {
            System.out.println("Keine Optionen vorhanden.");
            return;
        }
        Option best = options.get(0);
        for (Option o : options) {
            if (o.getTotalCost() < best.getTotalCost()) best = o;
        }
        System.out.println("Beste Option:\n" + best);
    }

    private static void exportCSV(List<Option> options) {
        if (options.isEmpty()) {
            System.out.println("Keine Optionen vorhanden.");
            return;
        }

        // 1) Alle unterschiedlichen Kostenarten sammeln
        Set<String> allCostNames = new LinkedHashSet<>();
        for (Option o : options) {
            for (CostItem item : o.costItems) {
                allCostNames.add(item.name);
            }
        }

        try (FileWriter fw = new FileWriter("reisen_detailliert.csv")) {
            // 2) Kopfzeile erstellen
            fw.write("Name;Startdatum;Enddatum;Dauer (Tage)");
            for (String costName : allCostNames) {
                fw.write(";" + costName + " (fix);" + costName + " (pro Tag)");
            }
            fw.write(";Gesamt\n");

            // 3) Daten schreiben
            SimpleDateFormat df = new SimpleDateFormat("dd.MM.yyyy");
            for (Option o : options) {
                fw.write(o.name + ";" + df.format(o.startDate) + ";" + df.format(o.endDate) + ";" + o.getDays());

                // Maps für fix und pro Tag
                Map<String, Double> fixMap = new HashMap<>();
                Map<String, Double> perDayMap = new HashMap<>();
                for (CostItem item : o.costItems) {
                    if (item.perDay) {
                        perDayMap.put(item.name, item.amount); // Betrag pro Tag
                    } else {
                        fixMap.put(item.name, item.amount); // fixer Betrag
                    }
                }

                for (String costName : allCostNames) {
                    Double fixVal = fixMap.get(costName);
                    Double perDayVal = perDayMap.get(costName);
                    fw.write(";" + (fixVal != null ? String.format("%.2f", fixVal) : ""));
                    fw.write(";" + (perDayVal != null ? String.format("%.2f", perDayVal) : ""));
                }

                fw.write(";" + String.format("%.2f", o.getTotalCost()) + "\n");
            }

            System.out.println("CSV-Datei 'reisen_detailliert.csv' erstellt.");
        } catch (IOException e) {
            System.out.println("Fehler beim CSV-Export: " + e.getMessage());
        }
    }


}
