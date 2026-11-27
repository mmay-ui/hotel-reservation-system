package hotel;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.util.ArrayList;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

/**
 * Billing screen: choose a reservation and see its receipt, add extra charges
 * (food, laundry, minibar), record deposits / payments / refunds, and give a discount.
 */
public class BillingPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient HotelManager manager;
    private final transient HotelFrame frame;
    private final JComboBox<String> idBox = new JComboBox<>();
    private boolean unpaidOnly = false;
    private final JLabel filterLabel = new JLabel();

    /** "unpaid" lists only bookings with a balance (used from the Dashboard). null lists all. */
    public void setFilter(String key) {
        unpaidOnly = "unpaid".equals(key);
        filterLabel.setText(unpaidOnly ? "  Showing only: unpaid bookings" : "");
    }
    private final JTextArea receiptArea = new JTextArea();
    private final JLabel balanceLabel = new JLabel(" ");
    private boolean updating = false; // stops the combo box from reacting while we refill it

    // extra charge
    private final JComboBox<String> chargeCategory = new JComboBox<>(Charge.CATEGORIES);
    private final JTextField chargeDescription = new JTextField(12);
    private final JTextField chargeAmount = new JTextField(8);
    // payment
    private final JComboBox<String> paymentType = new JComboBox<>(Payment.TYPES);
    private final JTextField paymentAmount = new JTextField(8);
    private final JComboBox<String> paymentMethod = new JComboBox<>(Payment.METHODS);
    private final JTextField paymentNote = new JTextField(12);
    // discount
    private final JTextField discountField = new JTextField(6);
    private final JButton discountButton = UiStyle.button("Apply Discount", UiStyle.NAVY);
    private final JButton removeChargeButton = UiStyle.button("Remove a Charge", UiStyle.RED);

    public BillingPanel(HotelManager manager, HotelFrame frame) {
        this.manager = manager;
        this.frame = frame;

        setLayout(new BorderLayout(0, 12));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(UiStyle.titleLabel("Billing and Receipt"), BorderLayout.NORTH);

        JPanel chooser = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        chooser.setOpaque(false);
        chooser.add(UiStyle.label("Reservation ID:"));
        idBox.setFont(UiStyle.BODY_FONT);
        idBox.addActionListener(e -> {
            if (!updating) {
                showSelectedReceipt();
            }
        });
        chooser.add(idBox);
        JButton showButton = UiStyle.button("Show Receipt", UiStyle.NAVY);
        showButton.addActionListener(e -> showSelectedReceipt());
        JButton printButton = UiStyle.button("Print Receipt", UiStyle.GRAY);
        printButton.addActionListener(e -> printReceipt());
        chooser.add(showButton);
        filterLabel.setFont(UiStyle.BOLD_FONT);
        filterLabel.setForeground(UiStyle.ORANGE);
        JButton allButton = UiStyle.button("Show All", UiStyle.GRAY);
        allButton.addActionListener(e -> {
            setFilter(null);
            refresh();
        });
        chooser.add(allButton);
        chooser.add(filterLabel);
        chooser.add(printButton);
        balanceLabel.setFont(UiStyle.HEADING_FONT);
        chooser.add(balanceLabel);
        top.add(chooser, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        receiptArea.setEditable(false);
        receiptArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        receiptArea.setMargin(new Insets(12, 16, 12, 16));
        JScrollPane receiptScroll = new JScrollPane(receiptArea);
        receiptScroll.setBorder(BorderFactory.createLineBorder(UiStyle.GOLD, 2));
        add(receiptScroll, BorderLayout.CENTER);

        JScrollPane controls = new JScrollPane(buildControls());
        controls.setBorder(null);
        controls.getViewport().setOpaque(false);
        controls.setOpaque(false);
        controls.setPreferredSize(new java.awt.Dimension(390, 0));
        add(controls, BorderLayout.EAST);

        refresh();
    }

    private JPanel buildControls() {
        JPanel column = new JPanel();
        column.setOpaque(false);
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));

        // ----- extra charge -----
        JPanel chargeForm = UiStyle.formPanel("Extra Charge (checked-in guests)");
        UiStyle.addFormField(chargeForm, 0, 0, "Category:", chargeCategory);
        UiStyle.addFormField(chargeForm, 0, 1, "Description:", chargeDescription);
        UiStyle.addFormField(chargeForm, 0, 2, "Amount:", chargeAmount);
        JButton addChargeButton = UiStyle.button("Add Charge", UiStyle.GREEN);
        addChargeButton.addActionListener(e -> UiStyle.safely(this, this::addCharge));
        removeChargeButton.addActionListener(e -> UiStyle.safely(this, this::removeCharge));
        addRow(chargeForm, 3, UiStyle.buttonRow(addChargeButton, removeChargeButton));
        column.add(chargeForm);

        // ----- payment -----
        JPanel paymentForm = UiStyle.formPanel("Deposit / Payment / Refund");
        UiStyle.addFormField(paymentForm, 0, 0, "Type:", paymentType);
        UiStyle.addFormField(paymentForm, 0, 1, "Amount:", paymentAmount);
        UiStyle.addFormField(paymentForm, 0, 2, "Method:", paymentMethod);
        UiStyle.addFormField(paymentForm, 0, 3, "Note:", paymentNote);
        JButton recordButton = UiStyle.button("Record", UiStyle.GREEN);
        JButton fullButton = UiStyle.button("Full Balance", UiStyle.NAVY_LIGHT);
        recordButton.addActionListener(e -> UiStyle.safely(this, this::recordPayment));
        fullButton.addActionListener(e -> fillFullBalance());
        addRow(paymentForm, 4, UiStyle.buttonRow(recordButton, fullButton));
        JLabel refundNote = UiStyle.label("Refunds: Admin only.");
        refundNote.setForeground(UiStyle.GRAY);
        addRow(paymentForm, 5, refundNote);
        column.add(paymentForm);

        // ----- discount -----
        JPanel discountForm = UiStyle.formPanel("Discount (Admin only)");
        UiStyle.addFormField(discountForm, 0, 0, "Percent (0-100):", discountField);
        discountButton.addActionListener(e -> UiStyle.safely(this, this::applyDiscount));
        addRow(discountForm, 1, discountButton);
        column.add(discountForm);
        return column;
    }

    private static void addRow(JPanel form, int row, javax.swing.JComponent component) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        form.add(component, c);
    }

    // =================== actions ===================

    private String selectedId() throws ReservationException {
        String id = (String) idBox.getSelectedItem();
        if (id == null) {
            throw new ReservationException("There are no reservations yet.");
        }
        return id;
    }

    private void addCharge() throws ReservationException {
        String id = selectedId();
        manager.addCharge(id, (String) chargeCategory.getSelectedItem(), chargeDescription.getText(),
                UiStyle.readNumber(chargeAmount, "Charge amount"));
        chargeDescription.setText("");
        chargeAmount.setText("");
        UiStyle.showInfo(this, "The charge was added to " + id + ".");
        frame.refreshAll();
    }

    private void removeCharge() throws ReservationException {
        String id = selectedId();
        Reservation res = manager.findReservation(id);
        ArrayList<Charge> list = res == null ? new ArrayList<>() : res.getCharges();
        if (list.isEmpty()) {
            throw new ReservationException("This reservation has no extra charges.");
        }
        String[] options = new String[list.size()];
        for (int i = 0; i < options.length; i++) {
            Charge c = list.get(i);
            options[i] = (i + 1) + ". " + c.getCategory() + " - " + c.getDescription() + " - " + Room.formatMoney(c.getAmount());
        }
        Object choice = JOptionPane.showInputDialog(this, "Which charge should be removed?", "Remove a charge",
                JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (choice != null) {
            for (int i = 0; i < options.length; i++) {
                if (options[i].equals(choice)) {
                    manager.removeCharge(id, i);
                }
            }
            frame.refreshAll();
        }
    }

    private void recordPayment() throws ReservationException {
        String id = selectedId();
        manager.addPayment(id, (String) paymentType.getSelectedItem(), UiStyle.readNumber(paymentAmount, "Amount"),
                (String) paymentMethod.getSelectedItem(), paymentNote.getText());
        paymentAmount.setText("");
        paymentNote.setText("");
        UiStyle.showInfo(this, paymentType.getSelectedItem() + " was recorded for " + id + ".");
        frame.refreshAll();
    }

    private void fillFullBalance() {
        Reservation res = manager.findReservation((String) idBox.getSelectedItem());
        if (res != null && res.getBalance() > 0) {
            paymentAmount.setText(String.format("%.2f", res.getBalance()));
            paymentType.setSelectedItem(Payment.PAYMENT);
        }
    }

    private void applyDiscount() throws ReservationException {
        String id = selectedId();
        manager.setDiscount(id, UiStyle.readNumber(discountField, "Discount"));
        UiStyle.showInfo(this, "The discount was applied to " + id + ".");
        frame.refreshAll();
    }

    private void printReceipt() {
        try {
            receiptArea.print();
        } catch (java.awt.print.PrinterException e) {
            UiStyle.showError(this, "The receipt could not be printed: " + e.getMessage());
        }
    }

    // =================== refreshing ===================

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        boolean admin = manager.isAdmin();
        discountButton.setEnabled(admin);
        discountField.setEnabled(admin);
        removeChargeButton.setEnabled(admin);
        updating = true;
        String previous = (String) idBox.getSelectedItem();
        idBox.removeAllItems();
        for (Reservation res : manager.sortReservations(manager.getAllReservations(), "Reservation ID")) {
            if (unpaidOnly && (res.getStatus().equals(Reservation.CANCELLED) || res.getBalance() <= 0.005)) {
                continue;
            }
            idBox.addItem(res.getReservationId());
        }
        if (previous != null) {
            idBox.setSelectedItem(previous);
        }
        updating = false;
        showSelectedReceipt();
    }

    /** Used by other screens (for example after check-out) to jump straight to one receipt. */
    public void showReceipt(String reservationId) {
        updating = true;
        idBox.setSelectedItem(reservationId);
        updating = false;
        showSelectedReceipt();
    }

    private void showSelectedReceipt() {
        String id = (String) idBox.getSelectedItem();
        if (id == null) {
            receiptArea.setText("\n  No reservations yet.\n  Make a reservation first, then come back here.");
            balanceLabel.setText(" ");
            return;
        }
        UiStyle.safely(this, () -> {
            receiptArea.setText(manager.getReceipt(id));
            receiptArea.setCaretPosition(0);
            double balance = manager.findReservation(id).getBalance();
            balanceLabel.setText(balance > 0.005 ? "   Balance due: " + Room.formatMoney(balance)
                    : balance < -0.005 ? "   Refund due: " + Room.formatMoney(-balance) : "   Fully paid");
            balanceLabel.setForeground(balance > 0.005 ? UiStyle.RED : UiStyle.GREEN);
        });
    }
}
