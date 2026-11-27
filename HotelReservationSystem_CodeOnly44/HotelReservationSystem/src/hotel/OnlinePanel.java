package hotel;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;

/** Online Booking screen (Admin only): start or stop the website where guests can book rooms. */
public class OnlinePanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient OnlineBookingServer server;
    private final JSpinner portSpinner = new JSpinner(new SpinnerNumberModel(8080, 1024, 65535, 1));
    private final JLabel statusLabel = new JLabel();
    private final JTextArea addressArea = new JTextArea();
    private final JButton startButton = UiStyle.button("Start Online Booking", UiStyle.GREEN);
    private final JButton stopButton = UiStyle.button("Stop", UiStyle.RED);
    private final JButton openButton = UiStyle.button("Open in Browser", UiStyle.NAVY);

    public OnlinePanel(OnlineBookingServer server) {
        this.server = server;

        setLayout(new BorderLayout(0, 14));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));
        add(UiStyle.titleLabel("Online Booking Website"), BorderLayout.NORTH);

        JPanel form = UiStyle.formPanel("Website");
        UiStyle.addFormField(form, 0, 0, "Port:", portSpinner);
        statusLabel.setFont(UiStyle.HEADING_FONT);
        java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
        c.gridx = 0;
        c.gridy = 1;
        c.gridwidth = 2;
        c.anchor = java.awt.GridBagConstraints.WEST;
        c.insets = new java.awt.Insets(8, 8, 4, 8);
        form.add(statusLabel, c);
        c.gridy = 2;
        form.add(UiStyle.buttonRow(startButton, stopButton, openButton), c);

        addressArea.setEditable(false);
        addressArea.setFont(UiStyle.BODY_FONT);
        addressArea.setLineWrap(true);
        addressArea.setWrapStyleWord(true);
        addressArea.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        addressArea.setBackground(UiStyle.WHITE);

        JPanel center = new JPanel(new BorderLayout(0, 14));
        center.setOpaque(false);
        center.add(form, BorderLayout.NORTH);
        center.add(addressArea, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        startButton.addActionListener(e -> UiStyle.safely(this, this::start));
        stopButton.addActionListener(e -> {
            server.stop();
            refresh();
        });
        openButton.addActionListener(e -> openBrowser());
        refresh();
    }

    private void start() throws ReservationException {
        try {
            server.start((Integer) portSpinner.getValue());
        } catch (IOException e) {
            throw new ReservationException("The website could not start on this port (maybe it is already used): "
                    + e.getMessage());
        }
        refresh();
    }

    private void openBrowser() {
        try {
            Desktop.getDesktop().browse(URI.create("http://localhost:" + server.getPort() + "/"));
        } catch (IOException | UnsupportedOperationException | IllegalArgumentException e) {
            UiStyle.showError(this, "Your computer could not open the browser. Type the address by yourself.");
        }
    }

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        boolean running = server.isRunning();
        startButton.setEnabled(!running);
        portSpinner.setEnabled(!running);
        stopButton.setEnabled(running);
        openButton.setEnabled(running);
        if (!running) {
            statusLabel.setText("Status: STOPPED");
            statusLabel.setForeground(UiStyle.RED);
            addressArea.setText("Guests cannot book online right now.\n\nPress 'Start Online Booking'. "
                    + "Then guests on the same WiFi / network can open the website on their phone or computer.\n\n"
                    + "Notes:\n- The website only works while this program is open.\n"
                    + "- It has no online payment: guests pay at the front desk.\n"
                    + "- Windows may ask you to allow Java through the firewall. Choose 'Allow' (private network).");
            return;
        }
        statusLabel.setText("Status: RUNNING on port " + server.getPort());
        statusLabel.setForeground(UiStyle.GREEN);
        StringBuilder sb = new StringBuilder("Guests can type one of these addresses in their browser:\n\n");
        sb.append("   http://localhost:").append(server.getPort()).append("/   (this computer only)\n");
        List<String> addresses = OnlineBookingServer.getLocalAddresses();
        for (String address : addresses) {
            sb.append("   http://").append(address).append(':').append(server.getPort()).append("/\n");
        }
        if (addresses.isEmpty()) {
            sb.append("\n(No network address was found. Connect to WiFi so other devices can reach you.)\n");
        }
        sb.append("\nOnline reservations appear in the Reservations list with the source 'Online'. "
                + "Guests who find no room can join the waitlist.");
        addressArea.setText(sb.toString());
    }
}
