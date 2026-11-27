package hotel;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.time.LocalDate;
import java.util.ArrayList;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Reservation screen: booking form + reservation list (JTable) +
 * Check In / Check Out / Extend-Change / Cancel / View Bill buttons + search and sort.
 */
public class ReservationPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final String[] COLUMNS = {"Reservation ID", "Guest Name", "Contact", "Room", "Guests",
        "Check-in", "Check-out", "Nights", "Total", "Paid", "Balance", "Status", "Source"};
    private static final int STATUS_COLUMN = 11;

    private final transient HotelManager manager;
    private final transient HotelFrame frame;

    // booking form
    private final JTextField nameField = new JTextField(14);
    private final JTextField contactField = new JTextField(14);
    private final JTextField emailField = new JTextField(14);
    private final JSpinner guestsSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));
    private final JComboBox<String> idTypeBox = new JComboBox<>(UiStyle.ID_CHOICES);
    private final JTextField idNumberField = new JTextField(14);
    private final JComboBox<Room> roomBox = new JComboBox<>();
    private final DatePickerField checkInPicker = new DatePickerField(LocalDate.now());
    private final DatePickerField checkOutPicker = new DatePickerField(LocalDate.now().plusDays(1));
    private final ImagePanel roomPreview = new ImagePanel("single-1").withText("Select a room", null)
            .withTitleFont(new java.awt.Font("Serif", java.awt.Font.BOLD, 18));
    private final JLabel totalLabel = new JLabel("-");

    // search and sort
    private final JTextField searchField = new JTextField(14);
    private final JComboBox<String> sortBox = new JComboBox<>(HotelManager.RESERVATION_SORT_OPTIONS);

    private final DefaultTableModel tableModel = UiStyle.readOnlyModel(COLUMNS);
    private final JTable table = new JTable(tableModel);

    public ReservationPanel(HotelManager manager, HotelFrame frame) {
        this.manager = manager;
        this.frame = frame;

        setLayout(new BorderLayout(0, 10));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(UiStyle.titleLabel("Reservations"), BorderLayout.NORTH);
        JPanel formRow = new JPanel(new BorderLayout(14, 0));
        formRow.setOpaque(false);
        formRow.add(buildBookingForm(), BorderLayout.CENTER);
        roomPreview.setPreferredSize(new java.awt.Dimension(180, 150));
        roomPreview.setBorder(BorderFactory.createLineBorder(UiStyle.GOLD, 2));
        formRow.add(roomPreview, BorderLayout.EAST);
        top.add(formRow, BorderLayout.CENTER);
        roomBox.addActionListener(e -> updateRoomPreview());
        add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(buildSearchBar(), BorderLayout.NORTH);
        UiStyle.styleTable(table);
        table.getColumnModel().getColumn(STATUS_COLUMN).setCellRenderer(new StatusRenderer());
        int[] widths = {100, 140, 105, 45, 50, 90, 90, 50, 100, 90, 90, 90, 80};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        center.add(new JScrollPane(table), BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        add(buildActionButtons(), BorderLayout.SOUTH);
        refresh();
    }

    // =================== building the screen ===================

    private JPanel buildBookingForm() {
        JPanel form = UiStyle.formPanel("New Reservation");
        UiStyle.addFormField(form, 0, 0, "Guest Name:", nameField);
        UiStyle.addFormField(form, 1, 0, "Contact Number:", contactField);
        UiStyle.addFormField(form, 0, 1, "E-mail (optional):", emailField);
        UiStyle.addFormField(form, 1, 1, "Number of Guests:", guestsSpinner);
        UiStyle.addFormField(form, 0, 2, "ID Type (optional):", idTypeBox);
        UiStyle.addFormField(form, 1, 2, "ID Number:", idNumberField);
        UiStyle.addFormField(form, 0, 3, "Room:", roomBox);
        UiStyle.addFormField(form, 1, 3, "Check-in:", checkInPicker);
        totalLabel.setFont(UiStyle.BOLD_FONT);
        totalLabel.setForeground(UiStyle.NAVY);
        UiStyle.addFormField(form, 0, 4, "Estimated Cost:", totalLabel);
        UiStyle.addFormField(form, 1, 4, "Check-out:", checkOutPicker);

        JButton calculateButton = UiStyle.button("Calculate Total", UiStyle.NAVY_LIGHT);
        JButton bookButton = UiStyle.button("Book Reservation", UiStyle.GREEN);
        JButton waitlistButton = UiStyle.button("Add to Waitlist", UiStyle.ORANGE);
        JButton clearButton = UiStyle.button("Clear Form", UiStyle.GRAY);
        calculateButton.addActionListener(e -> UiStyle.safely(this, this::calculateTotal));
        bookButton.addActionListener(e -> UiStyle.safely(this, this::bookReservation));
        waitlistButton.addActionListener(e -> UiStyle.safely(this, this::addToWaitlist));
        clearButton.addActionListener(e -> clearForm());

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 5;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        form.add(UiStyle.buttonRow(calculateButton, bookButton, waitlistButton, clearButton), c);
        return form;
    }

    private JPanel buildSearchBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        bar.setOpaque(false);
        bar.add(UiStyle.label("Search (reservation ID or guest name):"));
        searchField.setFont(UiStyle.BODY_FONT);
        bar.add(searchField);

        JButton searchButton = UiStyle.button("Search", UiStyle.NAVY);
        JButton showAllButton = UiStyle.button("Show All", UiStyle.GRAY);
        searchButton.addActionListener(e -> loadTable());
        showAllButton.addActionListener(e -> {
            searchField.setText("");
            setFilter(null);
            loadTable();
        });
        searchField.addActionListener(e -> loadTable());
        bar.add(searchButton);
        bar.add(showAllButton);
        bar.add(UiStyle.label("   Sort by:"));
        sortBox.setFont(UiStyle.BODY_FONT);
        sortBox.addActionListener(e -> loadTable());
        bar.add(sortBox);
        filterLabel.setFont(UiStyle.BOLD_FONT);
        filterLabel.setForeground(UiStyle.ORANGE);
        bar.add(filterLabel);
        return bar;
    }

    private JPanel buildActionButtons() {
        JButton checkInButton = UiStyle.button("Check In", UiStyle.GREEN);
        JButton checkOutButton = UiStyle.button("Check Out", UiStyle.ORANGE);
        JButton changeButton = UiStyle.button("Extend / Change", UiStyle.NAVY_LIGHT);
        JButton cancelButton = UiStyle.button("Cancel Reservation", UiStyle.RED);
        JButton billButton = UiStyle.button("View Bill", UiStyle.NAVY);

        checkInButton.addActionListener(e -> UiStyle.safely(this, this::checkInSelected));
        checkOutButton.addActionListener(e -> UiStyle.safely(this, this::checkOutSelected));
        changeButton.addActionListener(e -> UiStyle.safely(this, this::changeSelected));
        cancelButton.addActionListener(e -> UiStyle.safely(this, this::cancelSelected));
        billButton.addActionListener(e -> UiStyle.safely(this, this::viewBillOfSelected));

        return UiStyle.buttonRow(UiStyle.label("Select a row, then:"), checkInButton, checkOutButton,
                changeButton, cancelButton, billButton);
    }

    // =================== button actions ===================

    /** Shows the picture of the room chosen in the Room box (the room's own photo if it has one). */
    private String lastPreviewKey = "";
    private String filter = null; // null = all; "booked", "checkedin", "arrivals", "departures" (from the Dashboard)
    private final JLabel filterLabel = new JLabel();

    /** Shows only some reservations (used when a Dashboard card is clicked). null shows all. */
    public void setFilter(String key) {
        this.filter = key;
        searchField.setText("");
        String text = null;
        if ("booked".equals(key)) {
            text = "upcoming (booked) reservations";
        } else if ("checkedin".equals(key)) {
            text = "checked-in guests";
        } else if ("arrivals".equals(key)) {
            text = "arrivals today";
        } else if ("departures".equals(key)) {
            text = "departures today";
        }
        filterLabel.setText(text == null ? "" : "  Showing only: " + text);
    }

    private boolean passesFilter(Reservation res) {
        LocalDate today = LocalDate.now();
        if (filter == null) {
            return true;
        }
        switch (filter) {
            case "booked":
                return res.getStatus().equals(Reservation.BOOKED);
            case "checkedin":
                return res.getStatus().equals(Reservation.CHECKED_IN);
            case "arrivals":
                return res.getStatus().equals(Reservation.BOOKED) && res.getCheckInDate().equals(today);
            case "departures":
                return res.getStatus().equals(Reservation.CHECKED_IN) && !res.getCheckOutDate().isAfter(today);
            default:
                return true;
        }
    }


    private void updateRoomPreview() {
        Room room = (Room) roomBox.getSelectedItem();
        if (room == null) {
            return;
        }
        String key = room.getRoomNumber() + "|" + room.getPhoto() + "|" + room.getPricePerNight();
        if (key.equals(lastPreviewKey)) {
            return; // nothing changed (the list refreshes every few seconds)
        }
        lastPreviewKey = key;
        java.io.File file = manager.getFileManager().getPhotoFile(room.getPhoto());
        java.awt.image.BufferedImage own = null;
        if (file != null) {
            try {
                own = javax.imageio.ImageIO.read(file);
            } catch (java.io.IOException e) {
                own = null;
            }
        }
        if (own != null) {
            roomPreview.setCustomImage(own);
        } else {
            roomPreview.setImageName(HotelImages.forRoom(room.getRoomType(), room.getRoomNumber()));
        }
        roomPreview.setTitle(room.getRoomType() + " " + room.getRoomNumber());
        roomPreview.setSubtitle(Room.formatMoney(room.getPricePerNight()) + " / night");
    }

    private void calculateTotal() throws ReservationException {
        Room room = selectedRoom();
        LocalDate in = checkInPicker.getDate("Check-in");
        LocalDate out = checkOutPicker.getDate("Check-out");
        double charge = manager.estimateTotal(room.getRoomNumber(), in, out);
        double vat = Math.round(charge * manager.getVatPercent()) / 100.0;
        totalLabel.setText(Room.formatMoney(charge) + " + VAT " + Room.formatMoney(vat) + " = "
                + Room.formatMoney(charge + vat));
    }

    private void bookReservation() throws ReservationException {
        Room room = selectedRoom();
        LocalDate in = checkInPicker.getDate("Check-in");
        LocalDate out = checkOutPicker.getDate("Check-out");
        Reservation res = manager.makeReservation(nameField.getText(), contactField.getText(), emailField.getText(),
                UiStyle.idTypeFromChoice((String) idTypeBox.getSelectedItem()), idNumberField.getText(),
                (Integer) guestsSpinner.getValue(), room.getRoomNumber(), in, out);

        UiStyle.showInfo(this, "Reservation created!\n\n"
                + "Reservation ID: " + res.getReservationId() + "\n"
                + "Guest: " + res.getGuest().getName() + "\n"
                + "Room: " + res.getRoomNumber() + "  (" + res.getNumGuests() + " guest/s)\n"
                + "Nights: " + res.getNights() + "\n"
                + "Room charge: " + Room.formatMoney(res.calculateTotal()) + "\n"
                + "Total with VAT: " + Room.formatMoney(res.getGrandTotal()) + "\n\n"
                + "A confirmation SMS" + (res.getGuest().getEmail().isEmpty() ? "" : " and e-mail")
                + " was prepared (see Admin > Outbox).");
        clearForm();
        frame.refreshAll();
    }

    private void addToWaitlist() throws ReservationException {
        Room room = selectedRoom();
        WaitlistEntry entry = manager.addToWaitlist(nameField.getText(), contactField.getText(), emailField.getText(),
                room.getRoomType(), checkInPicker.getDate("Check-in"), checkOutPicker.getDate("Check-out"),
                (Integer) guestsSpinner.getValue());
        UiStyle.showInfo(this, entry.getGuest().getName() + " was added to the waitlist (" + entry.getId()
                + ") for a " + entry.getRoomType() + " room.\nOpen the Waitlist section to book when a room is free.");
        clearForm();
        frame.refreshAll();
    }

    private void checkInSelected() throws ReservationException {
        String id = selectedReservationId();
        Reservation res = manager.findReservation(id);
        // Ask for the guest's ID at check-in, if we do not have it yet
        if (res != null && !res.getGuest().hasIdDetails() && res.getStatus().equals(Reservation.BOOKED)) {
            JComboBox<String> typeBox = new JComboBox<>(UiStyle.ID_CHOICES);
            JTextField numberField = new JTextField(14);
            if (UiStyle.askForm(this, "Guest ID (leave 'None' to skip)", new String[]{"ID Type:", "ID Number:"},
                    new javax.swing.JComponent[]{typeBox, numberField})) {
                manager.updateGuestDetails(res.getGuest().getName(), res.getGuest().getContactNumber(),
                        res.getGuest().getEmail(), UiStyle.idTypeFromChoice((String) typeBox.getSelectedItem()),
                        numberField.getText());
            }
        }
        res = manager.checkIn(id);
        UiStyle.showInfo(this, res.getGuest().getName() + " is now checked in to room " + res.getRoomNumber() + ".");
        frame.refreshAll();
    }

    private void checkOutSelected() throws ReservationException {
        String id = selectedReservationId();
        Reservation current = manager.findReservation(id);
        boolean canCheckOut = current != null && current.getStatus().equals(Reservation.CHECKED_IN);
        if (canCheckOut) {
            String preview = manager.previewCheckOut(id, LocalDate.now());
            String question = "Check out reservation " + id + "?" + (preview.isEmpty() ? "" : "\n\n" + preview);
            if (!UiStyle.confirm(this, question)) {
                return;
            }
        }
        Reservation res = manager.checkOut(id);
        UiStyle.showInfo(this, res.getGuest().getName() + " has checked out.\nTotal bill: "
                + Room.formatMoney(res.getGrandTotal())
                + (res.getBalance() > 0 ? "\nBalance still to pay: " + Room.formatMoney(res.getBalance()) : "")
                + "\nThe receipt will be displayed next. Room " + res.getRoomNumber() + " now needs cleaning.");
        frame.refreshAll();
        frame.showBilling(id);
    }

    private void changeSelected() throws ReservationException {
        String id = selectedReservationId();
        Reservation res = manager.findReservation(id);
        if (res == null) {
            throw new ReservationException("Reservation '" + id + "' was not found.");
        }
        boolean checkedIn = res.getStatus().equals(Reservation.CHECKED_IN);
        if (!checkedIn && !res.getStatus().equals(Reservation.BOOKED)) {
            throw new ReservationException("Only 'Booked' or 'Checked-In' reservations can be changed. "
                    + id + " is " + res.getStatus() + ".");
        }
        DatePickerField inPicker = new DatePickerField(res.getCheckInDate());
        DatePickerField outPicker = new DatePickerField(res.getCheckOutDate());
        JComboBox<Room> rooms = new JComboBox<>();
        for (Room room : manager.sortRooms(manager.getAllRooms(), "Room Number")) {
            rooms.addItem(room);
            if (room.getRoomNumber() == res.getRoomNumber()) {
                rooms.setSelectedItem(room);
            }
        }
        JSpinner guests = new JSpinner(new SpinnerNumberModel(res.getNumGuests(), 1, 20, 1));
        if (checkedIn) {
            inPicker.setEnabled(false); // after check-in only the check-out date and guests can change
            rooms.setEnabled(false);
        }
        if (!UiStyle.askForm(this, (checkedIn ? "Extend stay " : "Change booking ") + id,
                new String[]{"Room:", "Check-in:", "Check-out:", "Guests:"},
                new javax.swing.JComponent[]{rooms, inPicker, outPicker, guests})) {
            return;
        }
        Room chosen = (Room) rooms.getSelectedItem();
        Reservation changed = manager.modifyReservation(id, chosen == null ? res.getRoomNumber() : chosen.getRoomNumber(),
                inPicker.getDate("Check-in"), outPicker.getDate("Check-out"), (Integer) guests.getValue());
        UiStyle.showInfo(this, "Reservation " + id + " was updated.\nRoom " + changed.getRoomNumber() + ", "
                + changed.getCheckInDate() + " to " + changed.getCheckOutDate() + " (" + changed.getNights()
                + " nights)\nNew total with VAT: " + Room.formatMoney(changed.getGrandTotal()));
        frame.refreshAll();
    }

    private void cancelSelected() throws ReservationException {
        String id = selectedReservationId();
        Reservation current = manager.findReservation(id);
        boolean canCancel = current != null && current.getStatus().equals(Reservation.BOOKED);
        if (canCancel && !UiStyle.confirm(this, "Cancel reservation " + id + "?")) {
            return;
        }
        Reservation res = manager.cancelReservation(id);
        String extra = res.getPaidTotal() > 0
                ? "\n\nNote: " + Room.formatMoney(res.getPaidTotal()) + " was already paid. An Admin can record a refund in Billing."
                : "";
        UiStyle.showInfo(this, "Reservation " + id + " was cancelled. The room is free for those dates again." + extra);
        frame.refreshAll();
    }

    private void viewBillOfSelected() throws ReservationException {
        frame.showBilling(selectedReservationId());
    }

    // =================== reading the form / table ===================

    private Room selectedRoom() throws ReservationException {
        Room room = (Room) roomBox.getSelectedItem();
        if (room == null) {
            throw new ReservationException("There are no rooms yet. Please add a room in the Rooms section first.");
        }
        return room;
    }

    private String selectedReservationId() throws ReservationException {
        int row = table.getSelectedRow();
        if (row < 0) {
            throw new ReservationException("Please select a reservation in the table first.");
        }
        return (String) tableModel.getValueAt(row, 0);
    }

    private void clearForm() {
        nameField.setText("");
        contactField.setText("");
        emailField.setText("");
        idNumberField.setText("");
        idTypeBox.setSelectedIndex(0);
        guestsSpinner.setValue(1);
        totalLabel.setText("-");
        checkInPicker.setDate(LocalDate.now());
        checkOutPicker.setDate(LocalDate.now().plusDays(1));
    }

    // =================== refreshing ===================

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        refreshRoomBox();
        loadTable();
    }

    private void refreshRoomBox() {
        Room previous = (Room) roomBox.getSelectedItem();
        roomBox.removeAllItems();
        for (Room room : manager.sortRooms(manager.getAllRooms(), "Room Number")) {
            roomBox.addItem(room);
            if (previous != null && room.getRoomNumber() == previous.getRoomNumber()) {
                roomBox.setSelectedItem(room); // keep the same room selected
            }
        }
    }

    private void loadTable() {
        int selectedRow = table.getSelectedRow();
        String selectedId = selectedRow >= 0 ? (String) tableModel.getValueAt(selectedRow, 0) : null;

        ArrayList<Reservation> found = manager.searchReservations(searchField.getText());
        ArrayList<Reservation> sorted = manager.sortReservations(found, (String) sortBox.getSelectedItem());
        tableModel.setRowCount(0);
        for (Reservation res : sorted) {
            if (!passesFilter(res)) {
                continue;
            }
            tableModel.addRow(new String[]{
                res.getReservationId(), res.getGuest().getName(), res.getGuest().getContactNumber(),
                String.valueOf(res.getRoomNumber()), String.valueOf(res.getNumGuests()),
                res.getCheckInDate().toString(), res.getCheckOutDate().toString(), String.valueOf(res.getNights()),
                Room.formatMoney(res.getGrandTotal()), Room.formatMoney(res.getPaidTotal()),
                Room.formatMoney(Math.max(0, res.getBalance())), res.getStatus(), res.getSource()
            });
        }
        for (int row = 0; row < tableModel.getRowCount(); row++) {
            if (tableModel.getValueAt(row, 0).equals(selectedId)) {
                table.setRowSelectionInterval(row, row);
            }
        }
    }

    /** Colors the Status column so it is easy to read. */
    private static class StatusRenderer extends DefaultTableCellRenderer {

        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Component cell = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            String status = String.valueOf(value);
            Color color = UiStyle.TEXT;
            if (status.equals(Reservation.BOOKED)) {
                color = UiStyle.NAVY_LIGHT;
            } else if (status.equals(Reservation.CHECKED_IN)) {
                color = UiStyle.GREEN;
            } else if (status.equals(Reservation.CHECKED_OUT)) {
                color = UiStyle.GRAY;
            } else if (status.equals(Reservation.CANCELLED)) {
                color = UiStyle.RED;
            }
            cell.setForeground(color);
            cell.setFont(UiStyle.BOLD_FONT);
            return cell;
        }
    }
}
