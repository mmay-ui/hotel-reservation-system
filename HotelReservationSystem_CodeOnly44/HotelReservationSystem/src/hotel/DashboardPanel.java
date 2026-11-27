package hotel;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JScrollPane;
import java.time.LocalDate;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * Dashboard: shows a summary (rooms, reservations, today's arrivals ...).
 * The numbers come from HotelManager. refresh() updates them.
 */
public class DashboardPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient HotelManager manager;

    private final JLabel totalRooms = createNumberLabel();
    private final JLabel availableRooms = createNumberLabel();
    private final JLabel needCleaning = createNumberLabel();
    private final JLabel totalReservations = createNumberLabel();
    private final JLabel waiting = createNumberLabel();
    private final JLabel booked = createNumberLabel();
    private final JLabel checkedIn = createNumberLabel();
    private final JLabel arrivals = createNumberLabel();
    private final JLabel departures = createNumberLabel();
    private final JLabel unpaid = createNumberLabel();

    private static final String[] TYPES = Room.ROOM_TYPES;
    private static final String[] TYPE_TEXT = {"Cozy and quiet. Perfect for solo travelers.",
        "Spacious room with a great view for two.", "More space, with a bathtub.",
        "Room for the whole family.", "Living area and a city view.",
        "Panoramic view, butler service."};
    private final JLabel[] typeInfo = new JLabel[TYPES.length];

    public DashboardPanel(HotelManager manager, java.util.function.BiConsumer<String, String> navigate) {
        this.manager = manager;

        setLayout(new BorderLayout(0, 16));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 16, 28));

        String who = manager.getCurrentUser() == null ? "" : ", " + manager.getCurrentUser().getUsername();
        ImagePanel hero = new ImagePanel("pool-night").withTopFade();
        hero.setLayout(new BorderLayout());
        hero.setBorder(BorderFactory.createEmptyBorder(18, 24, 16, 24));
        hero.setPreferredSize(new Dimension(100, 150));
        JLabel welcome = new JLabel("<html><span style='font-size:28px'>Welcome" + who + "</span><br>"
                + "<span style='font-size:13px;color:#F3E6C4'>" + HotelImages.HOTEL_NAME + "  |  Today is "
                + LocalDate.now() + "</span></html>");
        welcome.setFont(new Font("Serif", Font.BOLD, 28));
        welcome.setForeground(java.awt.Color.WHITE);
        hero.add(welcome, BorderLayout.NORTH);
        add(hero, BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridLayout(2, 5, 14, 12));
        cards.setOpaque(false);
        cards.add(createCard("Total Rooms", totalRooms, "Rooms", null, navigate));
        cards.add(createCard("Available Rooms", availableRooms, "Rooms", "available", navigate));
        cards.add(createCard("Rooms to Clean", needCleaning, "Rooms", "clean", navigate));
        cards.add(createCard("Total Reservations", totalReservations, "Reservations", null, navigate));
        cards.add(createCard("On the Waitlist", waiting, "Waitlist", null, navigate));
        cards.add(createCard("Booked (Upcoming)", booked, "Reservations", "booked", navigate));
        cards.add(createCard("Checked-In Guests", checkedIn, "Reservations", "checkedin", navigate));
        cards.add(createCard("Arrivals Today", arrivals, "Reservations", "arrivals", navigate));
        cards.add(createCard("Departures Today", departures, "Reservations", "departures", navigate));
        cards.add(createCard("Unpaid Bookings", unpaid, "Billing", "unpaid", navigate));

        JPanel center = new TrackingPanel(new BorderLayout(0, 16));
        center.setOpaque(false);
        center.add(cards, BorderLayout.NORTH);

        JPanel roomRow = new JPanel(new GridLayout(0, 3, 18, 18));
        roomRow.setOpaque(false);
        for (int i = 0; i < TYPES.length; i++) {
            roomRow.add(createRoomCard(i, navigate));
        }
        JPanel roomSection = new JPanel(new BorderLayout(0, 8));
        roomSection.setOpaque(false);
        JLabel roomsTitle = new JLabel("Discover Your Stay");
        roomsTitle.setFont(new Font("Serif", Font.BOLD, 22));
        roomsTitle.setForeground(UiStyle.NAVY);
        roomSection.add(roomsTitle, BorderLayout.NORTH);
        roomSection.add(roomRow, BorderLayout.CENTER);
        center.add(roomSection, BorderLayout.CENTER);

        JScrollPane scroll = new JScrollPane(center, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);
        refresh();
    }

    /** Reads the latest numbers from HotelManager. */
    public void refresh() {
        totalRooms.setText(String.valueOf(manager.getTotalRooms()));
        availableRooms.setText(String.valueOf(manager.getAvailableRoomCount()));
        needCleaning.setText(String.valueOf(manager.getRoomsNeedingCleaning()));
        totalReservations.setText(String.valueOf(manager.getTotalReservations()));
        waiting.setText(String.valueOf(manager.getWaitingCount()));
        booked.setText(String.valueOf(manager.countByStatus(Reservation.BOOKED)));
        checkedIn.setText(String.valueOf(manager.countByStatus(Reservation.CHECKED_IN)));
        arrivals.setText(String.valueOf(manager.getArrivalsToday()));
        departures.setText(String.valueOf(manager.getDeparturesToday()));
        int unpaidCount = 0;
        for (Reservation res : manager.getAllReservations()) {
            if (!res.getStatus().equals(Reservation.CANCELLED) && res.getBalance() > 0.005) {
                unpaidCount++;
            }
        }
        unpaid.setText(String.valueOf(unpaidCount));
        for (int i = 0; i < TYPES.length; i++) {
            int count = 0;
            int free = 0;
            double from = 0;
            for (Room room : manager.getAllRooms()) {
                if (room.getRoomType().equalsIgnoreCase(TYPES[i])) {
                    count++;
                    from = from == 0 ? room.getPricePerNight() : Math.min(from, room.getPricePerNight());
                    if ("Available".equalsIgnoreCase(room.getStatusText())) {
                        free++;
                    }
                }
            }
            typeInfo[i].setText(count == 0 ? "No rooms of this type yet"
                    : "<html><b style='font-size:15px;color:#1F3A5F'>From " + Room.formatMoney(from)
                    + " / night</b><br>" + free + " of " + count + " available now</html>");
        }
    }

    private JPanel createRoomCard(int index, java.util.function.BiConsumer<String, String> navigate) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(UiStyle.WHITE);
        card.setBorder(BorderFactory.createLineBorder(new java.awt.Color(0xE3D6B3)));
        typeInfo[index] = new JLabel();
        ImagePanel picture = new ImagePanel(HotelImages.forRoom(TYPES[index], 0));
        picture.setPreferredSize(new Dimension(100, 150));
        card.add(picture, BorderLayout.NORTH);
        JPanel info = new JPanel(new BorderLayout(0, 4));
        info.setOpaque(false);
        info.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        JLabel name = new JLabel(TYPES[index].endsWith("Suite") ? TYPES[index] : TYPES[index] + " Room");
        name.setFont(new Font("Serif", Font.BOLD, 19));
        name.setForeground(UiStyle.NAVY);
        JLabel text = UiStyle.label("<html>" + TYPE_TEXT[index] + "</html>");
        text.setForeground(UiStyle.GRAY);
        JPanel top = new JPanel(new GridLayout(2, 1));
        top.setOpaque(false);
        top.add(name);
        top.add(text);
        info.add(top, BorderLayout.NORTH);
        typeInfo[index].setFont(UiStyle.BODY_FONT);
        info.add(typeInfo[index], BorderLayout.CENTER);
        JButton view = UiStyle.button("View Rooms", UiStyle.GOLD);
        view.addActionListener(e -> navigate.accept("Rooms", null));
        JPanel south = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 4));
        south.setOpaque(false);
        south.add(view);
        info.add(south, BorderLayout.SOUTH);
        card.add(info, BorderLayout.CENTER);
        return card;
    }

    private static JLabel createNumberLabel() {
        JLabel label = new JLabel("0", SwingConstants.CENTER);
        label.setFont(UiStyle.TITLE_FONT.deriveFont(30f));
        label.setForeground(UiStyle.NAVY);
        return label;
    }

    private static JPanel createCard(String title, JLabel numberLabel, String section, String filter,
                                    java.util.function.BiConsumer<String, String> navigate) {
        JPanel card = new JPanel(new BorderLayout(0, 6));
        card.setBackground(UiStyle.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(5, 0, 0, 0, UiStyle.GOLD),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        JLabel titleLabel = UiStyle.label(title);
        titleLabel.setHorizontalAlignment(SwingConstants.CENTER);
        titleLabel.setForeground(UiStyle.GRAY);
        card.add(titleLabel, BorderLayout.NORTH);
        card.add(numberLabel, BorderLayout.CENTER);

        // clicking the card opens the matching section
        card.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        card.setToolTipText("Click to open " + section);
        card.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                navigate.accept(section, filter);
            }

            @Override
            public void mouseEntered(java.awt.event.MouseEvent e) {
                card.setBackground(new java.awt.Color(0xFFF6DD));
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent e) {
                card.setBackground(UiStyle.WHITE);
            }
        });
        return card;
    }

    /** A panel that always has the same width as the scroll area, so nothing is cut off on the right. */
    private static class TrackingPanel extends JPanel implements javax.swing.Scrollable {

        private static final long serialVersionUID = 1L;

        TrackingPanel(java.awt.LayoutManager layout) {
            super(layout);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle r, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle r, int orientation, int direction) {
            return 120;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
