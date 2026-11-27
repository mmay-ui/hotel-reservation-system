package hotel;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

/**
 * Small helper class that keeps the look of every screen the same
 * (colors, fonts, buttons, tables, message boxes).
 * Having it in ONE place avoids copy-pasting the same style code in every panel.
 */
public final class UiStyle {

    // Hotel theme: navy blue + gold on a warm cream background
    public static final Color NAVY = new Color(0x1F3A5F);
    public static final Color NAVY_LIGHT = new Color(0x2E4D78);
    public static final Color GOLD = new Color(0xC9A24D);
    public static final Color CREAM = new Color(0xFAF7F0);
    public static final Color WHITE = Color.WHITE;
    public static final Color TEXT = new Color(0x2B2B2B);
    public static final Color GREEN = new Color(0x2E7D32);
    public static final Color ORANGE = new Color(0xC25E00);
    public static final Color RED = new Color(0xB3261E);
    public static final Color GRAY = new Color(0x6B6B6B);

    public static final Font TITLE_FONT = new Font("SansSerif", Font.BOLD, 26);
    public static final Font HEADING_FONT = new Font("SansSerif", Font.BOLD, 16);
    public static final Font BODY_FONT = new Font("SansSerif", Font.PLAIN, 14);
    public static final Font BOLD_FONT = new Font("SansSerif", Font.BOLD, 14);

    private UiStyle() {
        // utility class: nobody should create an object of it
    }

    // ---------- safe button actions ----------

    /** A piece of GUI code that is allowed to throw ReservationException. */
    public interface GuiAction {
        void run() throws ReservationException;
    }

    /**
     * Runs an action inside try-catch so a button click can never crash the program.
     * A ReservationException shows its own message; any other problem shows a general message.
     */
    public static void safely(Component parent, GuiAction action) {
        try {
            action.run();
        } catch (ReservationException e) {
            showError(parent, e.getMessage());
        } catch (Exception e) {
            showError(parent, "Something unexpected happened: " + e.getMessage());
        }
    }

    // ---------- message boxes (JOptionPane) ----------

    public static void showInfo(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Success", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    public static boolean confirm(Component parent, String message) {
        int answer = JOptionPane.showConfirmDialog(parent, message, "Please confirm",
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        return answer == JOptionPane.YES_OPTION;
    }

    // ---------- styled components ----------

    public static JButton button(String text, Color background) {
        JButton button = new JButton(text);
        button.setFont(BOLD_FONT);
        button.setBackground(background);
        button.setForeground(WHITE);
        button.setOpaque(true);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(9, 16, 9, 16));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    public static JLabel titleLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(TITLE_FONT);
        label.setForeground(NAVY);
        return label;
    }

    public static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setFont(BODY_FONT);
        label.setForeground(TEXT);
        return label;
    }

    /** Makes a JTable look like the rest of the application. */
    public static void styleTable(JTable table) {
        table.setFont(BODY_FONT);
        table.setRowHeight(28);
        table.setGridColor(new Color(0xE2DCCB));
        table.setSelectionBackground(new Color(0xF1E3B9));
        table.setSelectionForeground(TEXT);
        table.setFillsViewportHeight(true);
        JTableHeader header = table.getTableHeader();
        header.setFont(BOLD_FONT);
        header.setBackground(NAVY);
        header.setForeground(WHITE);
        header.setReorderingAllowed(false);
    }

    /**
     * Adds "label + field" to a form that uses GridBagLayout.
     * column 0 = left pair, column 1 = right pair.
     */
    public static void addFormField(JPanel form, int column, int row, String labelText, JComponent field) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(6, 8, 6, 8);

        c.gridx = column * 2;
        c.anchor = GridBagConstraints.EAST;
        form.add(label(labelText), c);

        c.gridx = column * 2 + 1;
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1.0;
        field.setFont(BODY_FONT);
        form.add(field, c);
    }

    /** A white "card" panel with a title, used for forms. */
    public static JPanel formPanel(String title) {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(BorderFactory.createLineBorder(GOLD, 2), " " + title + " ",
                        javax.swing.border.TitledBorder.LEFT, javax.swing.border.TitledBorder.TOP,
                        HEADING_FONT, NAVY),
                BorderFactory.createEmptyBorder(6, 6, 6, 6)));
        return panel;
    }

    // ---------- shared helpers for the forms ----------

    /** ID type choices shown in a drop-down list ("None" means no ID given). */
    public static final String[] ID_CHOICES = {"None", "Passport", "Driver's License", "National ID", "UMID", "Other"};

    public static String idTypeFromChoice(String choice) {
        return "None".equals(choice) ? "" : choice;
    }

    public static void setIdChoice(javax.swing.JComboBox<String> box, String idType) {
        box.setSelectedItem(idType == null || idType.isEmpty() ? "None" : idType);
    }

    /** A table model whose cells cannot be edited (the user changes data with forms and buttons). */
    public static DefaultTableModel readOnlyModel(String[] columns) {
        return new DefaultTableModel(columns, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    /** A row of buttons / labels, left aligned. */
    public static JPanel buttonRow(JComponent... items) {
        JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 10, 4));
        row.setOpaque(false);
        for (JComponent item : items) {
            row.add(item);
        }
        return row;
    }

    /** Shows a small form in a dialog. Returns true when the user pressed OK. */
    public static boolean askForm(Component parent, String title, String[] labels, JComponent[] fields) {
        JPanel panel = new JPanel(new GridBagLayout());
        for (int i = 0; i < labels.length; i++) {
            addFormField(panel, 0, i, labels[i], fields[i]);
        }
        return JOptionPane.showConfirmDialog(parent, panel, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }

    /** Reads a number from a text field and gives a friendly error if it is not a number. */
    public static double readNumber(javax.swing.JTextField field, String name) throws ReservationException {
        String text = field.getText().trim().replace(",", "");
        if (text.isEmpty()) {
            throw new ReservationException(name + " is required.");
        }
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new ReservationException(name + " must be a number (example: 1500 or 1500.50).");
        }
    }
}
