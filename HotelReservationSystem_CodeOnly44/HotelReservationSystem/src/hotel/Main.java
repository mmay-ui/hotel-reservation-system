package hotel;

import java.util.List;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Starts the application.
 *
 * Steps: create FileManager -> create HotelManager -> load saved data ->
 *        (first run only) add sample rooms -> login window -> open the main window.
 */
public class Main {

    /** The folder where all the data files are stored (next to the project). */
    private static final String DATA_FOLDER = "data";

    private static HotelManager manager;
    private static OnlineBookingServer server;
    private static EmailNotifier email;
    private static boolean warningsShown = false;

    public static void main(String[] args) {
        // Swing programs should always be started on the "event dispatch thread"
        SwingUtilities.invokeLater(Main::startApplication);
    }

    private static void startApplication() {
        try {
            // The cross-platform look lets our hotel colors show on Windows, Mac and Linux
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception e) {
            // If this fails the default look is used. Nothing to worry about.
        }

        FileManager fileManager = new FileManager(DATA_FOLDER);
        manager = new HotelManager(fileManager);
        boolean firstRun = !manager.hasSavedData();

        manager.loadData();
        if (firstRun) {
            try {
                manager.addSampleRooms(); // so the demo is not empty on the first run
            } catch (ReservationException e) {
                JOptionPane.showMessageDialog(null, e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
        email = new EmailNotifier(fileManager);
        manager.setNotifier(email); // e-mails are really sent when Admin turns it on
        server = new OnlineBookingServer(manager);
        showLoginThenWindow();
    }

    /** Shows the login window; after a good login the main window opens. Called again after "Log Out". */
    private static void showLoginThenWindow() {
        if (!LoginDialog.showLogin(manager)) {
            server.stop();
            System.exit(0);
        }
        HotelFrame frame = new HotelFrame(manager, server, email, () -> {
            manager.logout();
            showLoginThenWindow();
        });
        frame.setVisible(true);

        User user = manager.getCurrentUser();
        if (user != null && (user.checkPassword("admin123") || user.checkPassword("reception123"))) {
            JOptionPane.showMessageDialog(frame, "You are still using the default password.\n"
                    + "Please press 'My Password' (bottom left) and choose a new one.",
                    "Change your password", JOptionPane.WARNING_MESSAGE);
        }

        // Tell the user if some lines in the saved files had to be skipped
        List<String> warnings = manager.getLoadWarnings();
        if (!warningsShown && !warnings.isEmpty()) {
            warningsShown = true;
            StringBuilder message = new StringBuilder("Some saved data could not be loaded:\n\n");
            for (int i = 0; i < warnings.size() && i < 8; i++) {
                message.append("- ").append(warnings.get(i)).append("\n");
            }
            if (warnings.size() > 8) {
                message.append("... and ").append(warnings.size() - 8).append(" more.\n");
            }
            message.append("\nA backup copy (.bak) of the problem file was saved in the data folder.");
            JOptionPane.showMessageDialog(frame, message.toString(), "Warning", JOptionPane.WARNING_MESSAGE);
        }
    }
}
