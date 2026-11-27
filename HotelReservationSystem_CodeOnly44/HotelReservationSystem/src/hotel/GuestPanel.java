package hotel;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

/** Guests screen: guest list with ID details, and the booking history of the selected guest. */
public class GuestPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient HotelManager manager;
    private final transient HotelFrame frame;
    private final JTextField searchField = new JTextField(16);
    private final DefaultTableModel guestModel = UiStyle.readOnlyModel(
            new String[]{"Guest Name", "Contact", "E-mail", "ID", "Visits", "Last Stay", "Total Billed"});
    private final DefaultTableModel historyModel = UiStyle.readOnlyModel(
            new String[]{"Reservation", "Room", "Guests", "Check-in", "Check-out", "Nights", "Total", "Status"});
    private final JTable guestTable = new JTable(guestModel);
    private final JTable historyTable = new JTable(historyModel);
    private transient ArrayList<HotelManager.GuestSummary> shown = new ArrayList<>();
    private boolean loading = false;

    public GuestPanel(HotelManager manager, HotelFrame frame) {
        this.manager = manager;
        this.frame = frame;

        setLayout(new BorderLayout(0, 12));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(UiStyle.titleLabel("Guests and History"), BorderLayout.NORTH);
        JButton searchButton = UiStyle.button("Search", UiStyle.NAVY);
        JButton showAllButton = UiStyle.button("Show All", UiStyle.GRAY);
        JButton editButton = UiStyle.button("Edit ID / E-mail", UiStyle.GREEN);
        searchButton.addActionListener(e -> loadGuests());
        searchField.addActionListener(e -> loadGuests());
        showAllButton.addActionListener(e -> {
            searchField.setText("");
            loadGuests();
        });
        editButton.addActionListener(e -> UiStyle.safely(this, this::editSelectedGuest));
        searchField.setFont(UiStyle.BODY_FONT);
        top.add(UiStyle.buttonRow(UiStyle.label("Search (name, contact or ID number):"), searchField,
                searchButton, showAllButton, editButton), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        UiStyle.styleTable(guestTable);
        UiStyle.styleTable(historyTable);
        guestTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !loading) {
                loadHistory();
            }
        });
        JPanel tables = new JPanel(new GridLayout(2, 1, 0, 10));
        tables.setOpaque(false);
        tables.add(wrap("Guests", guestTable));
        tables.add(wrap("Booking history of the selected guest", historyTable));
        add(tables, BorderLayout.CENTER);
        refresh();
    }

    private static JPanel wrap(String title, JTable table) {
        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setOpaque(false);
        panel.add(UiStyle.label(title), BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    private void editSelectedGuest() throws ReservationException {
        int row = guestTable.getSelectedRow();
        if (row < 0 || row >= shown.size()) {
            throw new ReservationException("Please select a guest first.");
        }
        Guest guest = shown.get(row).guest;
        JTextField email = new JTextField(guest.getEmail(), 16);
        JComboBox<String> idType = new JComboBox<>(UiStyle.ID_CHOICES);
        UiStyle.setIdChoice(idType, guest.getIdType());
        JTextField idNumber = new JTextField(guest.getIdNumber(), 16);
        if (UiStyle.askForm(this, "Details of " + guest.getName(), new String[]{"E-mail:", "ID Type:", "ID Number:"},
                new JComponent[]{email, idType, idNumber})) {
            manager.updateGuestDetails(guest.getName(), guest.getContactNumber(), email.getText(),
                    UiStyle.idTypeFromChoice((String) idType.getSelectedItem()), idNumber.getText());
            frame.refreshAll();
        }
    }

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        loadGuests();
    }

    private void loadGuests() {
        loading = true;
        int selectedRow = guestTable.getSelectedRow();
        String selectedKey = selectedRow >= 0 && selectedRow < shown.size() ? shown.get(selectedRow).guest.getKey() : null;
        shown = manager.getGuestSummaries(searchField.getText());
        guestModel.setRowCount(0);
        for (HotelManager.GuestSummary s : shown) {
            guestModel.addRow(new String[]{s.guest.getName(), s.guest.getContactNumber(), s.guest.getEmail(),
                s.guest.hasIdDetails() ? s.guest.getIdType() + " " + s.guest.getIdNumber() : "",
                String.valueOf(s.visits), s.lastStay == null ? "-" : s.lastStay.toString(),
                Room.formatMoney(s.totalBilled)});
        }
        for (int row = 0; row < shown.size(); row++) {
            if (shown.get(row).guest.getKey().equals(selectedKey)) {
                guestTable.setRowSelectionInterval(row, row);
            }
        }
        loading = false;
        loadHistory();
    }

    private void loadHistory() {
        historyModel.setRowCount(0);
        int row = guestTable.getSelectedRow();
        if (row < 0 || row >= shown.size()) {
            return;
        }
        for (Reservation res : manager.getReservationsForGuest(shown.get(row).guest)) {
            historyModel.addRow(new String[]{res.getReservationId(), String.valueOf(res.getRoomNumber()),
                String.valueOf(res.getNumGuests()), res.getCheckInDate().toString(), res.getCheckOutDate().toString(),
                String.valueOf(res.getNights()), Room.formatMoney(res.getGrandTotal()), res.getStatus()});
        }
    }
}
