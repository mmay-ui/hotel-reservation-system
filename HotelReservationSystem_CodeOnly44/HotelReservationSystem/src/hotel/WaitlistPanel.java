package hotel;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.time.LocalDate;
import java.util.ArrayList;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;

/** Waitlist screen: guests who want a room that is full. */
public class WaitlistPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient HotelManager manager;
    private final transient HotelFrame frame;

    private final JTextField nameField = new JTextField(14);
    private final JTextField contactField = new JTextField(14);
    private final JTextField emailField = new JTextField(14);
    private static String[] anyPlusTypes() {
        String[] all = new String[Room.ROOM_TYPES.length + 1];
        all[0] = "Any";
        System.arraycopy(Room.ROOM_TYPES, 0, all, 1, Room.ROOM_TYPES.length);
        return all;
    }

    private final JComboBox<String> typeBox = new JComboBox<>(anyPlusTypes());
    private final DatePickerField checkIn = new DatePickerField(LocalDate.now());
    private final DatePickerField checkOut = new DatePickerField(LocalDate.now().plusDays(1));
    private final JSpinner guests = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));

    private final DefaultTableModel model = UiStyle.readOnlyModel(new String[]{"ID", "Guest", "Contact", "Room Type",
        "Check-in", "Check-out", "Guests", "Added", "Status"});
    private final JTable table = new JTable(model);

    public WaitlistPanel(HotelManager manager, HotelFrame frame) {
        this.manager = manager;
        this.frame = frame;

        setLayout(new BorderLayout(0, 12));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(UiStyle.titleLabel("Waitlist"), BorderLayout.NORTH);
        top.add(buildForm(), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        UiStyle.styleTable(table);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JButton checkButton = UiStyle.button("Check for Free Rooms", UiStyle.NAVY);
        JButton bookButton = UiStyle.button("Book Selected", UiStyle.GREEN);
        JButton removeButton = UiStyle.button("Remove Selected", UiStyle.RED);
        checkButton.addActionListener(e -> UiStyle.safely(this, this::checkMatches));
        bookButton.addActionListener(e -> UiStyle.safely(this, this::bookSelected));
        removeButton.addActionListener(e -> UiStyle.safely(this, this::removeSelected));
        add(UiStyle.buttonRow(UiStyle.label("Select a row, then:"), bookButton, removeButton, checkButton),
                BorderLayout.SOUTH);
        refresh();
    }

    private JPanel buildForm() {
        JPanel form = UiStyle.formPanel("Add Guest to Waitlist");
        UiStyle.addFormField(form, 0, 0, "Guest Name:", nameField);
        UiStyle.addFormField(form, 1, 0, "Contact Number:", contactField);
        UiStyle.addFormField(form, 0, 1, "E-mail (optional):", emailField);
        UiStyle.addFormField(form, 1, 1, "Room Type:", typeBox);
        UiStyle.addFormField(form, 0, 2, "Check-in:", checkIn);
        UiStyle.addFormField(form, 1, 2, "Check-out:", checkOut);
        UiStyle.addFormField(form, 0, 3, "Guests:", guests);
        JButton addButton = UiStyle.button("Add to Waitlist", UiStyle.GREEN);
        addButton.addActionListener(e -> UiStyle.safely(this, this::addEntry));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 4;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        form.add(addButton, c);
        return form;
    }

    private void addEntry() throws ReservationException {
        WaitlistEntry entry = manager.addToWaitlist(nameField.getText(), contactField.getText(), emailField.getText(),
                (String) typeBox.getSelectedItem(), checkIn.getDate("Check-in"), checkOut.getDate("Check-out"),
                (Integer) guests.getValue());
        UiStyle.showInfo(this, entry.getGuest().getName() + " was added to the waitlist as " + entry.getId() + ".");
        nameField.setText("");
        contactField.setText("");
        emailField.setText("");
        frame.refreshAll();
    }

    private void checkMatches() throws ReservationException {
        int count = manager.checkWaitlist();
        UiStyle.showInfo(this, count == 0 ? "No room is free yet for the guests who are waiting."
                : count + " waiting guest/s now have a room available. They were notified (see Admin > Outbox).");
        frame.refreshAll();
    }

    private String selectedId() throws ReservationException {
        int row = table.getSelectedRow();
        if (row < 0) {
            throw new ReservationException("Please select a waitlist entry first.");
        }
        return (String) model.getValueAt(row, 0);
    }

    private void bookSelected() throws ReservationException {
        Reservation res = manager.bookFromWaitlist(selectedId());
        UiStyle.showInfo(this, "Reservation " + res.getReservationId() + " was created in room " + res.getRoomNumber()
                + " for " + res.getGuest().getName() + ".");
        frame.refreshAll();
    }

    private void removeSelected() throws ReservationException {
        String id = selectedId();
        if (UiStyle.confirm(this, "Remove " + id + " from the waitlist?")) {
            manager.removeFromWaitlist(id);
            frame.refreshAll();
        }
    }

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        int selectedRow = table.getSelectedRow();
        String selectedId = selectedRow >= 0 ? (String) model.getValueAt(selectedRow, 0) : null;
        ArrayList<WaitlistEntry> list = manager.getWaitlist();
        model.setRowCount(0);
        for (WaitlistEntry e : list) {
            model.addRow(new String[]{e.getId(), e.getGuest().getName(), e.getGuest().getContactNumber(),
                e.getRoomType(), e.getCheckIn().toString(), e.getCheckOut().toString(),
                String.valueOf(e.getNumGuests()), e.getCreatedOn().toString(), e.getStatus()});
        }
        for (int row = 0; row < model.getRowCount(); row++) {
            if (model.getValueAt(row, 0).equals(selectedId)) {
                table.setRowSelectionInterval(row, row);
            }
        }
    }
}
