package hotel;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Window;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * A date field with a "Pick" button that opens a small month calendar.
 * (Java Swing has no built-in date picker, so we made a simple one.)
 * The user can still type the date as yyyy-MM-dd.
 */
public class DatePickerField extends JPanel {

    private static final long serialVersionUID = 1L;

    private final JTextField field = new JTextField(9);
    private final JButton pickButton = new JButton("Pick");

    public DatePickerField(LocalDate initial) {
        super(new BorderLayout(4, 0));
        setOpaque(false);
        field.setFont(UiStyle.BODY_FONT);
        field.setText(initial == null ? "" : initial.toString());
        pickButton.setFont(UiStyle.BODY_FONT);
        pickButton.setMargin(new Insets(2, 8, 2, 8));
        pickButton.setFocusPainted(false);
        pickButton.addActionListener(e -> showPicker());
        add(field, BorderLayout.CENTER);
        add(pickButton, BorderLayout.EAST);
    }

    public JTextField getTextField() {
        return field;
    }

    public String getText() {
        return field.getText();
    }

    public void setDate(LocalDate date) {
        field.setText(date == null ? "" : date.toString());
    }

    /** Reads the date. Gives a friendly error if it is empty or not in the format yyyy-MM-dd. */
    public LocalDate getDate(String fieldName) throws ReservationException {
        String text = field.getText().trim();
        if (text.isEmpty()) {
            throw new ReservationException(fieldName + " date is required.");
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new ReservationException(fieldName + " date '" + text
                    + "' is not valid. Use the Pick button or the format yyyy-MM-dd (example: " + LocalDate.now() + ").");
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        field.setEnabled(enabled);
        pickButton.setEnabled(enabled);
    }

    // =================== the calendar pop-up ===================

    private void showPicker() {
        LocalDate selected;
        try {
            selected = LocalDate.parse(field.getText().trim());
        } catch (DateTimeParseException e) {
            selected = LocalDate.now();
        }
        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "Choose a date", Dialog.ModalityType.APPLICATION_MODAL);
        YearMonth[] current = {YearMonth.from(selected)};
        LocalDate chosen = selected;

        JLabel title = new JLabel("", SwingConstants.CENTER);
        title.setFont(UiStyle.HEADING_FONT);
        JPanel grid = new JPanel(new GridLayout(0, 7, 3, 3));
        grid.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));

        JButton previous = new JButton("<");
        JButton next = new JButton(">");
        JButton todayButton = new JButton("Today");
        previous.addActionListener(e -> {
            current[0] = current[0].minusMonths(1);
            fill(grid, title, current[0], chosen, dialog);
        });
        next.addActionListener(e -> {
            current[0] = current[0].plusMonths(1);
            fill(grid, title, current[0], chosen, dialog);
        });
        todayButton.addActionListener(e -> {
            field.setText(LocalDate.now().toString());
            dialog.dispose();
        });

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(8, 10, 0, 10));
        header.add(previous, BorderLayout.WEST);
        header.add(title, BorderLayout.CENTER);
        header.add(next, BorderLayout.EAST);

        JPanel footer = new JPanel();
        footer.add(todayButton);

        dialog.setLayout(new BorderLayout());
        dialog.add(header, BorderLayout.NORTH);
        dialog.add(grid, BorderLayout.CENTER);
        dialog.add(footer, BorderLayout.SOUTH);
        fill(grid, title, current[0], chosen, dialog);
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void fill(JPanel grid, JLabel title, YearMonth month, LocalDate selected, JDialog dialog) {
        grid.removeAll();
        title.setText(month.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.getYear());
        for (String dayName : new String[]{"Su", "Mo", "Tu", "We", "Th", "Fr", "Sa"}) {
            JLabel label = new JLabel(dayName, SwingConstants.CENTER);
            label.setFont(UiStyle.BOLD_FONT);
            grid.add(label);
        }
        int blanks = month.atDay(1).getDayOfWeek().getValue() % 7; // Sunday = 0
        for (int i = 0; i < blanks; i++) {
            grid.add(new JLabel(""));
        }
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            LocalDate date = month.atDay(day);
            JButton button = new JButton(String.valueOf(day));
            button.setFont(UiStyle.BODY_FONT);
            button.setMargin(new Insets(4, 6, 4, 6));
            button.setFocusPainted(false);
            if (date.equals(selected)) {
                button.setBackground(UiStyle.GOLD);
            }
            if (date.equals(LocalDate.now())) {
                button.setBorder(BorderFactory.createLineBorder(UiStyle.NAVY, 2));
            }
            button.addActionListener(e -> {
                field.setText(date.toString());
                dialog.dispose();
            });
            grid.add(button);
        }
        grid.revalidate();
        grid.repaint();
        dialog.pack();
    }
}
