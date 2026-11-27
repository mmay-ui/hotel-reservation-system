package hotel;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.WindowConstants;

/** The login window. The program only opens after a correct username and password. */
public class LoginDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final HotelManager manager;
    private final JTextField usernameField = new JTextField(20);
    private final JPasswordField passwordField = new JPasswordField(20);
    private final JButton loginButton = UiStyle.button("Log In", UiStyle.GREEN);
    private boolean loggedIn = false;
    private int failedAttempts = 0;

    private LoginDialog(HotelManager manager) {
        super((java.awt.Frame) null, "Hotel Reservation System - Login", Dialog.ModalityType.APPLICATION_MODAL);
        this.manager = manager;
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        // the whole window is a hotel picture, with a see-through login card in the middle
        ImagePanel root = new ImagePanel("lobby").withTitleFont(new java.awt.Font("Serif", java.awt.Font.BOLD, 34));
        root.setLayout(new java.awt.GridBagLayout());
        root.setPreferredSize(new java.awt.Dimension(900, 560));

        GlassPanel card = new GlassPanel(225, 30);
        card.setLayout(new BorderLayout(0, 16));
        card.setBorder(BorderFactory.createEmptyBorder(34, 50, 34, 50));

        JLabel title = new JLabel("<html><div style='text-align:center'>" + HotelImages.HOTEL_NAME.toUpperCase()
                + "<br><span style='font-size:14px;color:#333333;font-weight:normal'>Hotel Reservation System"
                + " &nbsp;|&nbsp; Staff Login</span></div></html>", SwingConstants.CENTER);
        title.setFont(new java.awt.Font("Serif", java.awt.Font.BOLD, 30));
        title.setForeground(UiStyle.NAVY);
        card.add(title, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        UiStyle.addFormField(form, 0, 0, "Username:", usernameField);
        UiStyle.addFormField(form, 0, 1, "Password:", passwordField);
        java.awt.Font big = new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 17);
        usernameField.setFont(big);
        passwordField.setFont(big);
        usernameField.setPreferredSize(new java.awt.Dimension(260, 36));
        passwordField.setPreferredSize(new java.awt.Dimension(260, 36));
        card.add(form, BorderLayout.CENTER);

        JButton exitButton = UiStyle.button("Exit", UiStyle.GRAY);
        loginButton.addActionListener(e -> attemptLogin());
        exitButton.addActionListener(e -> dispose());
        JPanel buttons = UiStyle.buttonRow(loginButton, exitButton);
        buttons.setOpaque(false);
        buttons.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 10, 4));
        card.add(buttons, BorderLayout.SOUTH);
        root.add(card);

        setContentPane(root);
        getRootPane().setDefaultButton(loginButton); // pressing Enter logs in
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
    }

    private void attemptLogin() {
        try {
            manager.login(usernameField.getText(), new String(passwordField.getPassword()));
            loggedIn = true;
            dispose();
        } catch (ReservationException e) {
            failedAttempts++;
            passwordField.setText("");
            UiStyle.showError(this, e.getMessage());
            if (failedAttempts >= 3) { // slow down guessing: wait 5 seconds after 3 wrong tries
                loginButton.setEnabled(false);
                Timer timer = new Timer(5000, ev -> loginButton.setEnabled(true));
                timer.setRepeats(false);
                timer.start();
            }
        }
    }

    /** Shows the login window. Returns true if the user logged in, false if they closed it. */
    public static boolean showLogin(HotelManager manager) {
        LoginDialog dialog = new LoginDialog(manager);
        dialog.setVisible(true); // waits here until the dialog closes
        return dialog.loggedIn;
    }
}
