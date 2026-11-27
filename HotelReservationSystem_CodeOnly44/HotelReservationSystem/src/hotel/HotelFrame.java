package hotel;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.Timer;
import javax.swing.WindowConstants;

/**
 * The main window. It has a navy navigation bar on the left and a CardLayout
 * on the right that shows ONE section at a time (Dashboard, Rooms, ...).
 * Admin-only sections (Reports, Online Booking, Admin) are hidden from receptionists.
 */
public class HotelFrame extends JFrame {

    private static final long serialVersionUID = 1L;

    private static final String DASHBOARD = "Dashboard";
    private static final String ROOMS = "Rooms";
    private static final String RESERVATIONS = "Reservations";
    private static final String CALENDAR = "Calendar";
    private static final String GUESTS = "Guests";
    private static final String WAITLIST = "Waitlist";
    private static final String BILLING = "Billing";
    private static final String REPORTS = "Reports";
    private static final String ONLINE = "Online Booking";
    private static final String ADMIN = "Admin";

    private final transient HotelManager manager;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentPanel = new JPanel(cardLayout);
    private final Map<String, JButton> navButtons = new LinkedHashMap<>();

    private final DashboardPanel dashboardPanel;
    private final RoomPanel roomPanel;
    private final ReservationPanel reservationPanel;
    private final CalendarPanel calendarPanel;
    private final GuestPanel guestPanel;
    private final WaitlistPanel waitlistPanel;
    private final BillingPanel billingPanel;
    private final ReportPanel reportPanel;
    private final OnlinePanel onlinePanel;
    private final AdminPanel adminPanel;
    private long lastVersion = -1;

    public HotelFrame(HotelManager manager, OnlineBookingServer server, EmailNotifier email, Runnable onLogout) {
        super("Hotel Reservation System");
        this.manager = manager;
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setSize(1280, 820);
        setMinimumSize(new Dimension(1150, 740));
        setLocationRelativeTo(null); // center on screen
        setLayout(new BorderLayout());

        dashboardPanel = new DashboardPanel(manager, this::showSection);
        roomPanel = new RoomPanel(manager, this);
        reservationPanel = new ReservationPanel(manager, this);
        calendarPanel = new CalendarPanel(manager);
        guestPanel = new GuestPanel(manager, this);
        waitlistPanel = new WaitlistPanel(manager, this);
        billingPanel = new BillingPanel(manager, this);
        reportPanel = new ReportPanel(manager);
        onlinePanel = new OnlinePanel(server);
        adminPanel = new AdminPanel(manager, this, email);

        contentPanel.add(dashboardPanel, DASHBOARD);
        contentPanel.add(roomPanel, ROOMS);
        contentPanel.add(reservationPanel, RESERVATIONS);
        contentPanel.add(calendarPanel, CALENDAR);
        contentPanel.add(guestPanel, GUESTS);
        contentPanel.add(waitlistPanel, WAITLIST);
        contentPanel.add(billingPanel, BILLING);
        contentPanel.add(reportPanel, REPORTS);
        contentPanel.add(onlinePanel, ONLINE);
        contentPanel.add(adminPanel, ADMIN);

        add(buildNavigationBar(onLogout), BorderLayout.WEST);
        add(contentPanel, BorderLayout.CENTER);
        showSection(DASHBOARD);

        // The online booking website can change data at any time, so check for changes every 3 seconds.
        Timer timer = new Timer(3000, e -> {
            if (manager.getVersion() != lastVersion) {
                refreshAll();
            }
        });
        timer.start();
    }

    private JPanel buildNavigationBar(Runnable onLogout) {
        JPanel nav = new JPanel();
        nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));
        nav.setBackground(UiStyle.NAVY);
        nav.setBorder(BorderFactory.createEmptyBorder(18, 12, 18, 12));
        nav.setPreferredSize(new Dimension(210, 0));

        JLabel title = new JLabel("<html><div style='text-align:center'>HOTEL<br>RESERVATION<br>SYSTEM</div></html>");
        title.setFont(UiStyle.HEADING_FONT.deriveFont(20f));
        title.setForeground(UiStyle.GOLD);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        nav.add(title);
        nav.add(Box.createRigidArea(new Dimension(0, 16)));

        addNavButton(nav, DASHBOARD);
        addNavButton(nav, ROOMS);
        addNavButton(nav, RESERVATIONS);
        addNavButton(nav, CALENDAR);
        addNavButton(nav, GUESTS);
        addNavButton(nav, WAITLIST);
        addNavButton(nav, BILLING);
        if (manager.isAdmin()) {
            addNavButton(nav, REPORTS);
            addNavButton(nav, ONLINE);
            addNavButton(nav, ADMIN);
        }

        nav.add(Box.createVerticalGlue());
        User user = manager.getCurrentUser();
        JLabel userLabel = new JLabel("<html><div style='text-align:center'>Logged in as<br><b>"
                + (user == null ? "?" : user.getUsername()) + "</b> (" + (user == null ? "" : user.getRole())
                + ")</div></html>");
        userLabel.setFont(UiStyle.BODY_FONT.deriveFont(12f));
        userLabel.setForeground(java.awt.Color.WHITE);
        userLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        nav.add(userLabel);
        nav.add(Box.createRigidArea(new Dimension(0, 8)));

        JButton passwordButton = smallButton("My Password", UiStyle.NAVY_LIGHT);
        passwordButton.addActionListener(e -> UiStyle.safely(this, this::changeOwnPassword));
        nav.add(passwordButton);
        nav.add(Box.createRigidArea(new Dimension(0, 6)));
        JButton logoutButton = smallButton("Log Out", UiStyle.ORANGE);
        logoutButton.addActionListener(e -> {
            dispose();
            onLogout.run();
        });
        nav.add(logoutButton);
        nav.add(Box.createRigidArea(new Dimension(0, 6)));
        JButton exitButton = smallButton("Exit", UiStyle.RED);
        exitButton.addActionListener(e -> {
            if (UiStyle.confirm(this, "Exit the program?\n(All your data is already saved.)")) {
                dispose();
                System.exit(0);
            }
        });
        nav.add(exitButton);
        return nav;
    }

    private JButton smallButton(String text, java.awt.Color color) {
        JButton button = UiStyle.button(text, color);
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setMaximumSize(new Dimension(186, 34));
        return button;
    }

    private void addNavButton(JPanel nav, String sectionName) {
        JButton button = UiStyle.button(sectionName, UiStyle.NAVY_LIGHT);
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setMaximumSize(new Dimension(186, 38));
        button.addActionListener(e -> showSection(sectionName));
        navButtons.put(sectionName, button);
        nav.add(button);
        nav.add(Box.createRigidArea(new Dimension(0, 6)));
    }

    private void changeOwnPassword() throws ReservationException {
        JPasswordField newPassword = new JPasswordField(14);
        if (UiStyle.askForm(this, "Change my password", new String[]{"New password:"},
                new javax.swing.JComponent[]{newPassword})) {
            manager.changePassword(manager.getCurrentUser().getUsername(), new String(newPassword.getPassword()));
            UiStyle.showInfo(this, "Your password was changed.");
        }
    }

    /** Shows one section and highlights its navigation button. */
    public final void showSection(String sectionName) {
        showSection(sectionName, null);
    }

    /** Shows one section, optionally with a filter (for example "unpaid" in Billing). */
    public final void showSection(String sectionName, String filter) {
        roomPanel.setFilter(ROOMS.equals(sectionName) ? filter : null);
        reservationPanel.setFilter(RESERVATIONS.equals(sectionName) ? filter : null);
        billingPanel.setFilter(BILLING.equals(sectionName) ? filter : null);
        refreshAll();
        cardLayout.show(contentPanel, sectionName);
        for (Map.Entry<String, JButton> entry : navButtons.entrySet()) {
            boolean active = entry.getKey().equals(sectionName);
            entry.getValue().setBackground(active ? UiStyle.GOLD : UiStyle.NAVY_LIGHT);
        }
    }

    /** Opens the Billing section with one reservation's receipt already selected. */
    public void showBilling(String reservationId) {
        showSection(BILLING);
        billingPanel.showReceipt(reservationId);
    }

    /** Tells every panel to reload its numbers and tables from HotelManager. */
    public final void refreshAll() {
        lastVersion = manager.getVersion();
        dashboardPanel.refresh();
        roomPanel.refresh();
        reservationPanel.refresh();
        calendarPanel.refresh();
        guestPanel.refresh();
        waitlistPanel.refresh();
        billingPanel.refresh();
        reportPanel.refresh();
        onlinePanel.refresh();
        adminPanel.refresh();
    }
}
