package hotel;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Calendar view of room availability: one row per room, one column per day of the month.
 * B = booked, I = guest checked in, O = guest checked out (past stay), empty = free.
 * Click a colored cell to see who is staying.
 */
public class CalendarPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient HotelManager manager;
    private YearMonth month = YearMonth.now();
    private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
    private final JTable table = new JTable();

    public CalendarPanel(HotelManager manager) {
        this.manager = manager;

        setLayout(new BorderLayout(0, 12));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(UiStyle.titleLabel("Availability Calendar"), BorderLayout.NORTH);

        JButton previous = UiStyle.button("<  Previous", UiStyle.NAVY);
        JButton next = UiStyle.button("Next  >", UiStyle.NAVY);
        JButton todayButton = UiStyle.button("This Month", UiStyle.GRAY);
        previous.addActionListener(e -> {
            month = month.minusMonths(1);
            refresh();
        });
        next.addActionListener(e -> {
            month = month.plusMonths(1);
            refresh();
        });
        todayButton.addActionListener(e -> {
            month = YearMonth.now();
            refresh();
        });
        monthLabel.setFont(UiStyle.HEADING_FONT.deriveFont(20f));
        monthLabel.setForeground(UiStyle.NAVY);
        monthLabel.setPreferredSize(new java.awt.Dimension(220, 30));
        JPanel nav = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        nav.setOpaque(false);
        nav.add(previous);
        nav.add(monthLabel);
        nav.add(next);
        nav.add(todayButton);
        nav.add(legend("B", "Booked", UiStyle.NAVY_LIGHT));
        nav.add(legend("I", "Checked-in", UiStyle.GREEN));
        nav.add(legend("O", "Checked-out", UiStyle.GRAY));
        top.add(nav, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        UiStyle.styleTable(table);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.setRowHeight(30);
        table.setCellSelectionEnabled(true);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                showDetails(table.rowAtPoint(e.getPoint()), table.columnAtPoint(e.getPoint()));
            }
        });
        add(new JScrollPane(table), BorderLayout.CENTER);
        refresh();
    }

    private static JLabel legend(String code, String text, Color color) {
        JLabel label = new JLabel(" " + code + " = " + text + " ");
        label.setOpaque(true);
        label.setBackground(color);
        label.setForeground(Color.WHITE);
        label.setFont(UiStyle.BOLD_FONT);
        return label;
    }

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        monthLabel.setText(month.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.getYear());
        int days = month.lengthOfMonth();
        String[] columns = new String[days + 2];
        columns[0] = "Room";
        columns[1] = "Type";
        for (int d = 1; d <= days; d++) {
            columns[d + 1] = String.valueOf(d);
        }
        DefaultTableModel model = UiStyle.readOnlyModel(columns);
        for (Room room : manager.sortRooms(manager.getAllRooms(), "Room Number")) {
            String[] row = new String[days + 2];
            row[0] = String.valueOf(room.getRoomNumber());
            row[1] = room.getRoomType() + (room.getHousekeeping().equals(Room.HK_MAINT) ? " (maint.)" : "");
            for (int d = 1; d <= days; d++) {
                Reservation res = manager.findReservationOnNight(room.getRoomNumber(), month.atDay(d));
                row[d + 1] = res == null ? "" : res.getStatus().equals(Reservation.BOOKED) ? "B"
                        : res.getStatus().equals(Reservation.CHECKED_IN) ? "I" : "O";
            }
            model.addRow(row);
        }
        table.setModel(model);
        table.getColumnModel().getColumn(0).setPreferredWidth(55);
        table.getColumnModel().getColumn(1).setPreferredWidth(110);
        DayRenderer renderer = new DayRenderer(month);
        for (int d = 2; d < columns.length; d++) {
            table.getColumnModel().getColumn(d).setPreferredWidth(26);
            table.getColumnModel().getColumn(d).setCellRenderer(renderer);
        }
    }

    private void showDetails(int row, int column) {
        if (row < 0 || column < 2) {
            return;
        }
        int roomNumber = Integer.parseInt((String) table.getValueAt(row, 0));
        Reservation res = manager.findReservationOnNight(roomNumber, month.atDay(column - 1));
        if (res == null) {
            return;
        }
        UiStyle.showInfo(this, res.getReservationId() + " - " + res.getStatus() + "\nGuest: " + res.getGuest().getName()
                + " (" + res.getGuest().getContactNumber() + ")\nRoom " + res.getRoomNumber() + ", "
                + res.getCheckInDate() + " to " + res.getCheckOutDate() + " (" + res.getNights() + " nights)\n"
                + "Guests: " + res.getNumGuests() + "\nBalance: " + Room.formatMoney(Math.max(0, res.getBalance())));
    }

    /** Colors a day cell by its code. */
    private static class DayRenderer extends DefaultTableCellRenderer {

        private static final long serialVersionUID = 1L;
        private final YearMonth month;

        DayRenderer(YearMonth month) {
            this.month = month;
            setHorizontalAlignment(SwingConstants.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, false, false, row, column);
            String code = String.valueOf(value);
            setFont(UiStyle.BOLD_FONT);
            setForeground(Color.WHITE);
            if (code.equals("B")) {
                setBackground(UiStyle.NAVY_LIGHT);
            } else if (code.equals("I")) {
                setBackground(UiStyle.GREEN);
            } else if (code.equals("O")) {
                setBackground(UiStyle.GRAY);
            } else {
                setBackground(Color.WHITE);
            }
            boolean isToday = month.atDay(column - 1).equals(LocalDate.now());
            setBorder(isToday ? BorderFactory.createMatteBorder(0, 2, 0, 2, UiStyle.GOLD) : null);
            return this;
        }
    }
}
