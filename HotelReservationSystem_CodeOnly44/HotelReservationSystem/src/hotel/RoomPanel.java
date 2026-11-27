package hotel;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.Image;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Room Management screen: add, update, delete, search and sort rooms,
 * room details (floor, beds, guests, amenities, photo) and housekeeping status.
 * This class only handles the screen. The real rules are in HotelManager.
 */
public class RoomPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final String[] COLUMNS = {"Room", "Type", "Floor", "Beds", "Max Guests", "Price per Night",
        "Status", "Amenities"};

    private final transient HotelManager manager;
    private final transient HotelFrame frame;

    // form fields
    private final JTextField roomNumberField = new JTextField(8);
    private final JComboBox<String> typeBox = new JComboBox<>(Room.ROOM_TYPES);
    private final JTextField priceField = new JTextField(8);
    private final JSpinner floorSpinner = new JSpinner(new SpinnerNumberModel(1, 0, 100, 1));
    private final JSpinner bedsSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 10, 1));
    private final JSpinner maxGuestsSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 20, 1));
    private final JTextField amenitiesField = new JTextField(18);
    private final JComboBox<String> housekeepingBox = new JComboBox<>(Room.HOUSEKEEPING);

    // photo
    private final JLabel photoLabel = new JLabel("No photo", SwingConstants.CENTER);
    private transient File pendingPhoto = null;

    // buttons that only an Admin may use
    private final JButton addButton = UiStyle.button("Add Room", UiStyle.GREEN);
    private final JButton updateButton = UiStyle.button("Update Room", UiStyle.NAVY);
    private final JButton deleteButton = UiStyle.button("Delete Room", UiStyle.RED);
    private final JButton photoButton = UiStyle.button("Choose Photo...", UiStyle.NAVY_LIGHT);

    // search and sort
    private final JTextField searchField = new JTextField(14);
    private final JComboBox<String> sortBox = new JComboBox<>(HotelManager.ROOM_SORT_OPTIONS);

    private final DefaultTableModel tableModel = UiStyle.readOnlyModel(COLUMNS);
    private final JTable table = new JTable(tableModel);
    private boolean loading = false; // true while the table is being refilled

    public RoomPanel(HotelManager manager, HotelFrame frame) {
        this.manager = manager;
        this.frame = frame;

        setLayout(new BorderLayout(0, 12));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(UiStyle.titleLabel("Room Management"), BorderLayout.NORTH);
        top.add(buildFormPanel(), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(buildSearchBar(), BorderLayout.NORTH);
        UiStyle.styleTable(table);
        int[] widths = {55, 70, 50, 50, 80, 110, 120, 300};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !loading) {
                fillFormFromSelectedRow();
            }
        });
        center.add(new JScrollPane(table), BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        showDefaultPicture();
        refresh();
    }

    // =================== building the screen ===================

    private JPanel buildFormPanel() {
        JPanel form = UiStyle.formPanel("Room Details");
        UiStyle.addFormField(form, 0, 0, "Room Number:", roomNumberField);
        UiStyle.addFormField(form, 1, 0, "Room Type:", typeBox);
        UiStyle.addFormField(form, 0, 1, "Price per Night:", priceField);
        UiStyle.addFormField(form, 1, 1, "Floor:", floorSpinner);
        UiStyle.addFormField(form, 0, 2, "Beds:", bedsSpinner);
        UiStyle.addFormField(form, 1, 2, "Max Guests:", maxGuestsSpinner);
        UiStyle.addFormField(form, 0, 3, "Amenities:", amenitiesField);
        UiStyle.addFormField(form, 1, 3, "Housekeeping:", housekeepingBox);

        addButton.addActionListener(e -> UiStyle.safely(this, this::addRoom));
        updateButton.addActionListener(e -> UiStyle.safely(this, this::updateRoom));
        deleteButton.addActionListener(e -> UiStyle.safely(this, this::deleteRoom));
        JButton statusButton = UiStyle.button("Set Housekeeping", UiStyle.ORANGE);
        statusButton.addActionListener(e -> UiStyle.safely(this, this::setHousekeeping));
        JButton clearButton = UiStyle.button("Clear Form", UiStyle.GRAY);
        clearButton.addActionListener(e -> clearForm());
        photoButton.addActionListener(e -> choosePhoto());
        typeBox.addActionListener(e -> {
            if (showingDefault) {
                showDefaultPicture();
            }
        });

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 4;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        form.add(UiStyle.buttonRow(addButton, updateButton, deleteButton, statusButton, clearButton), c);

        // photo area on the right
        photoLabel.setPreferredSize(new Dimension(260, 170));
        photoLabel.setBorder(BorderFactory.createLineBorder(UiStyle.GOLD, 1));
        photoLabel.setFont(UiStyle.BODY_FONT);
        photoLabel.setForeground(UiStyle.GRAY);
        JPanel photoPanel = new JPanel(new BorderLayout(0, 6));
        photoPanel.setOpaque(false);
        photoPanel.add(photoLabel, BorderLayout.CENTER);
        photoPanel.add(photoButton, BorderLayout.SOUTH);

        JPanel wrapper = new JPanel(new BorderLayout(14, 0));
        wrapper.setOpaque(false);
        wrapper.add(form, BorderLayout.CENTER);
        wrapper.add(photoPanel, BorderLayout.EAST);
        return wrapper;
    }

    private JPanel buildSearchBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        bar.setOpaque(false);
        bar.add(UiStyle.label("Search (room number or type):"));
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

    // =================== button actions ===================

    private void addRoom() throws ReservationException {
        int number = readRoomNumber();
        manager.addRoom(number, (String) typeBox.getSelectedItem(), UiStyle.readNumber(priceField, "Price per night"),
                (Integer) floorSpinner.getValue(), (Integer) bedsSpinner.getValue(),
                (Integer) maxGuestsSpinner.getValue(), amenitiesField.getText());
        savePendingPhoto(number);
        UiStyle.showInfo(this, "Room " + number + " was added successfully.");
        clearForm();
        frame.refreshAll();
    }

    private void updateRoom() throws ReservationException {
        int number = readRoomNumber();
        manager.updateRoomDetails(number, (String) typeBox.getSelectedItem(),
                UiStyle.readNumber(priceField, "Price per night"), (Integer) floorSpinner.getValue(),
                (Integer) bedsSpinner.getValue(), (Integer) maxGuestsSpinner.getValue(), amenitiesField.getText());
        savePendingPhoto(number);
        UiStyle.showInfo(this, "Room " + number + " was updated successfully.");
        frame.refreshAll();
    }

    private void deleteRoom() throws ReservationException {
        int number = readRoomNumber();
        if (!UiStyle.confirm(this, "Delete room " + number + "? This cannot be undone.")) {
            return;
        }
        manager.deleteRoom(number);
        UiStyle.showInfo(this, "Room " + number + " was deleted.");
        clearForm();
        frame.refreshAll();
    }

    private void setHousekeeping() throws ReservationException {
        int number = readRoomNumber();
        manager.setHousekeeping(number, (String) housekeepingBox.getSelectedItem());
        UiStyle.showInfo(this, "Room " + number + " is now: " + housekeepingBox.getSelectedItem() + ".");
        frame.refreshAll();
    }

    private void savePendingPhoto(int roomNumber) throws ReservationException {
        if (pendingPhoto != null) {
            manager.setRoomPhoto(roomNumber, pendingPhoto);
            pendingPhoto = null;
        }
    }

    private void choosePhoto() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Pictures (PNG, JPG, GIF)", "png", "jpg", "jpeg", "gif"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            pendingPhoto = chooser.getSelectedFile();
            showPicture(pendingPhoto);
            photoLabel.setToolTipText("This photo is saved when you press Add Room or Update Room.");
        }
    }

    // =================== reading the form ===================

    private int readRoomNumber() throws ReservationException {
        String text = roomNumberField.getText().trim();
        if (text.isEmpty()) {
            throw new ReservationException("Room number is required.");
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new ReservationException("Room number must be a whole number (example: 101).");
        }
    }

    private void clearForm() {
        roomNumberField.setText("");
        priceField.setText("");
        amenitiesField.setText("");
        typeBox.setSelectedIndex(0);
        housekeepingBox.setSelectedIndex(0);
        floorSpinner.setValue(1);
        bedsSpinner.setValue(1);
        maxGuestsSpinner.setValue(2);
        pendingPhoto = null;
        showDefaultPicture();
        table.clearSelection();
    }

    private void fillFormFromSelectedRow() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        Room room = manager.findRoom(Integer.parseInt((String) tableModel.getValueAt(row, 0)));
        if (room != null) {
            roomNumberField.setText(String.valueOf(room.getRoomNumber()));
            typeBox.setSelectedItem(room.getRoomType());
            priceField.setText(String.valueOf(room.getPricePerNight()));
            floorSpinner.setValue(room.getFloor());
            bedsSpinner.setValue(room.getBedCount());
            maxGuestsSpinner.setValue(room.getMaxGuests());
            amenitiesField.setText(room.getAmenities());
            housekeepingBox.setSelectedItem(room.getHousekeeping());
            pendingPhoto = null;
            File file = manager.getFileManager().getPhotoFile(room.getPhoto());
            if (file != null) {
                showPicture(file);
            } else {
                showDefaultPicture();
            }
        }
    }

    private boolean showingDefault = true;
    private String filter = null; // null = all rooms; "available" or "clean" (set from the Dashboard)
    private final JLabel filterLabel = new JLabel();

    /** Shows only some rooms (used when a Dashboard card is clicked). null shows all. */
    public void setFilter(String key) {
        this.filter = key;
        searchField.setText("");
        filterLabel.setText("available".equals(key) ? "  Showing only: available rooms"
                : "clean".equals(key) ? "  Showing only: rooms that need cleaning" : "");
    }


    /** No photo chosen: show a sample picture for the room type. */
    private void showDefaultPicture() {
        int number = 0;
        try {
            number = Integer.parseInt(roomNumberField.getText().trim());
        } catch (NumberFormatException e) {
            number = 0;
        }
        java.awt.image.BufferedImage image = HotelImages.cover(
                HotelImages.forRoom((String) typeBox.getSelectedItem(), number), 258, 168);
        if (image != null) {
            photoLabel.setText("");
            photoLabel.setIcon(new ImageIcon(image));
            photoLabel.setToolTipText("Sample picture for this room type. Press 'Choose Photo' to use your own.");
        } else {
            photoLabel.setIcon(null);
            photoLabel.setText("No photo");
        }
        showingDefault = true;
    }

    private void showPicture(File file) {
        try {
            Image image = ImageIO.read(file);
            if (image == null) {
                throw new IOException("not a picture");
            }
            photoLabel.setText("");
            photoLabel.setIcon(new ImageIcon(image.getScaledInstance(258, 168, Image.SCALE_SMOOTH)));
            showingDefault = false;
        } catch (IOException e) {
            photoLabel.setIcon(null);
            photoLabel.setText("Cannot show photo");
        }
    }

    // =================== table ===================

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        boolean admin = manager.isAdmin();
        addButton.setEnabled(admin);
        updateButton.setEnabled(admin);
        deleteButton.setEnabled(admin);
        photoButton.setEnabled(admin);
        loadTable();
    }

    private void loadTable() {
        loading = true;
        int selectedRow = table.getSelectedRow();
        String selectedNumber = selectedRow >= 0 ? (String) tableModel.getValueAt(selectedRow, 0) : null;

        ArrayList<Room> found = manager.searchRooms(searchField.getText());
        ArrayList<Room> sorted = manager.sortRooms(found, (String) sortBox.getSelectedItem());
        tableModel.setRowCount(0);
        for (Room room : sorted) {
            if ("available".equals(filter) && !room.isAvailable()) {
                continue;
            }
            if ("clean".equals(filter) && !room.getHousekeeping().equals(Room.HK_DIRTY)) {
                continue;
            }
            tableModel.addRow(new String[]{
                String.valueOf(room.getRoomNumber()), room.getRoomType(), String.valueOf(room.getFloor()),
                String.valueOf(room.getBedCount()), String.valueOf(room.getMaxGuests()),
                Room.formatMoney(room.getPricePerNight()), room.getStatusText(), room.getAmenities()
            });
        }
        for (int row = 0; row < tableModel.getRowCount(); row++) {
            if (tableModel.getValueAt(row, 0).equals(selectedNumber)) {
                table.setRowSelectionInterval(row, row);
            }
        }
        loading = false;
    }
}
