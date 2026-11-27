package hotel;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.time.LocalDate;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;

/** Admin screen: users, seasonal pricing, settings (VAT and check-out fees) and the message outbox. */
public class AdminPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient HotelManager manager;
    private final transient HotelFrame frame;
    private final transient EmailNotifier email;

    // users
    private final DefaultTableModel userModel = UiStyle.readOnlyModel(new String[]{"Username", "Role"});
    private final JTable userTable = new JTable(userModel);
    private final JTextField usernameField = new JTextField(12);
    private final JPasswordField passwordField = new JPasswordField(12);
    private final JComboBox<String> roleBox = new JComboBox<>(User.ROLES);

    // seasons
    private final DefaultTableModel seasonModel = UiStyle.readOnlyModel(new String[]{"Season", "Start", "End", "Price"});
    private final JTable seasonTable = new JTable(seasonModel);
    private final JTextField seasonName = new JTextField(12);
    private final DatePickerField seasonStart = new DatePickerField(LocalDate.now());
    private final DatePickerField seasonEnd = new DatePickerField(LocalDate.now().plusDays(7));
    private final JSpinner seasonPercent = new JSpinner(new SpinnerNumberModel(150, 10, 500, 5));

    // settings
    private final JTextField vatField = new JTextField(6);
    private final JTextField earlyField = new JTextField(6);
    private final JTextField lateField = new JTextField(6);

    // e-mail
    private final JCheckBox emailEnabled = new JCheckBox("Send real e-mails to guests");
    private final JTextField emailHost = new JTextField(18);
    private final JTextField emailPort = new JTextField(6);
    private final JComboBox<String> emailSecurity = new JComboBox<>(EmailNotifier.SECURITY_CHOICES);
    private final JTextField emailUser = new JTextField(22);
    private final JPasswordField emailPassword = new JPasswordField(22);
    private final JTextField emailFromName = new JTextField(22);
    private final JTextField emailTestTo = new JTextField(22);

    // outbox
    private final JTextArea outboxArea = new JTextArea();

    public AdminPanel(HotelManager manager, HotelFrame frame, EmailNotifier email) {
        this.manager = manager;
        this.email = email;
        this.frame = frame;

        setLayout(new BorderLayout(0, 12));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));
        add(UiStyle.titleLabel("Admin"), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiStyle.BOLD_FONT);
        tabs.addTab("Users", buildUsersTab());
        tabs.addTab("Seasonal Pricing", buildSeasonTab());
        tabs.addTab("Settings", buildSettingsTab());
        tabs.addTab("E-mail", buildEmailTab());
        tabs.addTab("Outbox (SMS / E-mail)", buildOutboxTab());
        add(tabs, BorderLayout.CENTER);
        refresh();
    }

    // =================== users ===================

    private JPanel buildUsersTab() {
        JPanel tab = new JPanel(new BorderLayout(0, 10));
        tab.setBackground(UiStyle.CREAM);
        tab.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JPanel form = UiStyle.formPanel("Add a User");
        UiStyle.addFormField(form, 0, 0, "Username:", usernameField);
        UiStyle.addFormField(form, 1, 0, "Password:", passwordField);
        UiStyle.addFormField(form, 0, 1, "Role:", roleBox);
        JButton add = UiStyle.button("Add User", UiStyle.GREEN);
        JButton reset = UiStyle.button("Reset Password", UiStyle.NAVY);
        JButton delete = UiStyle.button("Delete User", UiStyle.RED);
        add.addActionListener(e -> UiStyle.safely(this, this::addUser));
        reset.addActionListener(e -> UiStyle.safely(this, this::resetPassword));
        delete.addActionListener(e -> UiStyle.safely(this, this::deleteUser));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        form.add(UiStyle.buttonRow(add, reset, delete), c);
        tab.add(form, BorderLayout.NORTH);
        UiStyle.styleTable(userTable);
        tab.add(new JScrollPane(userTable), BorderLayout.CENTER);
        return tab;
    }

    private void addUser() throws ReservationException {
        manager.addUser(usernameField.getText(), new String(passwordField.getPassword()), (String) roleBox.getSelectedItem());
        UiStyle.showInfo(this, "User '" + usernameField.getText().trim().toLowerCase() + "' was added.");
        usernameField.setText("");
        passwordField.setText("");
        frame.refreshAll();
    }

    private String selectedUser() throws ReservationException {
        int row = userTable.getSelectedRow();
        if (row < 0) {
            throw new ReservationException("Please select a user first.");
        }
        return (String) userModel.getValueAt(row, 0);
    }

    private void resetPassword() throws ReservationException {
        String username = selectedUser();
        JPasswordField newPassword = new JPasswordField(14);
        if (UiStyle.askForm(this, "New password for " + username, new String[]{"New password:"},
                new javax.swing.JComponent[]{newPassword})) {
            manager.changePassword(username, new String(newPassword.getPassword()));
            UiStyle.showInfo(this, "The password of '" + username + "' was changed.");
        }
    }

    private void deleteUser() throws ReservationException {
        String username = selectedUser();
        if (UiStyle.confirm(this, "Delete the user '" + username + "'?")) {
            manager.deleteUser(username);
            frame.refreshAll();
        }
    }

    // =================== seasons ===================

    private JPanel buildSeasonTab() {
        JPanel tab = new JPanel(new BorderLayout(0, 10));
        tab.setBackground(UiStyle.CREAM);
        tab.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JPanel form = UiStyle.formPanel("Add a Season (100 = normal price, 150 = 50% higher, 80 = 20% lower)");
        UiStyle.addFormField(form, 0, 0, "Season Name:", seasonName);
        UiStyle.addFormField(form, 1, 0, "Price %:", seasonPercent);
        UiStyle.addFormField(form, 0, 1, "Start Date:", seasonStart);
        UiStyle.addFormField(form, 1, 1, "End Date:", seasonEnd);
        JButton add = UiStyle.button("Add Season", UiStyle.GREEN);
        JButton delete = UiStyle.button("Delete Selected Season", UiStyle.RED);
        add.addActionListener(e -> UiStyle.safely(this, this::addSeason));
        delete.addActionListener(e -> UiStyle.safely(this, this::deleteSeason));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        form.add(UiStyle.buttonRow(add, delete), c);
        tab.add(form, BorderLayout.NORTH);
        UiStyle.styleTable(seasonTable);
        tab.add(new JScrollPane(seasonTable), BorderLayout.CENTER);
        return tab;
    }

    private void addSeason() throws ReservationException {
        manager.addSeason(seasonName.getText(), seasonStart.getDate("Start"), seasonEnd.getDate("End"),
                (Integer) seasonPercent.getValue());
        UiStyle.showInfo(this, "The season was added. New bookings in these dates use the seasonal price.");
        seasonName.setText("");
        frame.refreshAll();
    }

    private void deleteSeason() throws ReservationException {
        manager.deleteSeason(seasonTable.getSelectedRow());
        frame.refreshAll();
    }

    // =================== settings ===================

    private JPanel buildSettingsTab() {
        JPanel tab = new JPanel(new BorderLayout(0, 10));
        tab.setBackground(UiStyle.CREAM);
        tab.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JPanel form = UiStyle.formPanel("Billing Settings");
        UiStyle.addFormField(form, 0, 0, "VAT % added to new bookings:", vatField);
        UiStyle.addFormField(form, 0, 1, "Early check-out fee % (of unused nights):", earlyField);
        UiStyle.addFormField(form, 0, 2, "Late check-out fee % (of nightly rate, per day):", lateField);
        JButton save = UiStyle.button("Save Settings", UiStyle.GREEN);
        save.addActionListener(e -> UiStyle.safely(this, this::saveSettings));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 3;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        form.add(save, c);
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(form, BorderLayout.NORTH);
        tab.add(wrapper, BorderLayout.CENTER);
        return tab;
    }

    private void saveSettings() throws ReservationException {
        manager.updateSettings(UiStyle.readNumber(vatField, "VAT"), UiStyle.readNumber(earlyField, "Early check-out fee"),
                UiStyle.readNumber(lateField, "Late check-out fee"));
        UiStyle.showInfo(this, "Settings were saved. VAT applies to new bookings only (old bills do not change).");
    }

    // =================== e-mail ===================

    private JPanel buildEmailTab() {
        JPanel tab = new JPanel(new BorderLayout(0, 10));
        tab.setBackground(UiStyle.CREAM);
        tab.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JPanel form = UiStyle.formPanel("Real E-mail (SMTP)");
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        emailEnabled.setOpaque(false);
        emailEnabled.setFont(UiStyle.BOLD_FONT);
        form.add(emailEnabled, c);
        UiStyle.addFormField(form, 0, 1, "SMTP Server:", emailHost);
        UiStyle.addFormField(form, 1, 1, "Port:", emailPort);
        UiStyle.addFormField(form, 0, 2, "Security:", emailSecurity);
        UiStyle.addFormField(form, 1, 2, "Sender Name:", emailFromName);
        UiStyle.addFormField(form, 0, 3, "Your E-mail:", emailUser);
        UiStyle.addFormField(form, 1, 3, "App Password:", emailPassword);
        UiStyle.addFormField(form, 0, 4, "Send test to:", emailTestTo);
        JButton save = UiStyle.button("Save E-mail Settings", UiStyle.GREEN);
        JButton test = UiStyle.button("Send Test E-mail", UiStyle.NAVY);
        save.addActionListener(e -> UiStyle.safely(this, this::saveEmail));
        test.addActionListener(e -> UiStyle.safely(this, this::testEmail));
        c.gridy = 5;
        form.add(UiStyle.buttonRow(save, test), c);
        JLabel help = new JLabel("<html><b>Gmail:</b> server smtp.gmail.com, port 465, Security SSL, your Gmail address, and an "
                + "<b>App Password</b> (Google Account > Security > 2-Step Verification > App passwords). "
                + "Do NOT use your normal Gmail password.<br>Outlook: smtp-mail.outlook.com, port 587, STARTTLS.<br>"
                + "Guests get an e-mail only if they typed their e-mail address. SMS is not sent (it needs a paid provider); "
                + "SMS lines stay in the Outbox. The password is saved in data/email.properties - keep that file private.</html>");
        help.setFont(UiStyle.BODY_FONT);
        help.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        JPanel wrapper = new JPanel(new BorderLayout(0, 10));
        wrapper.setOpaque(false);
        wrapper.add(form, BorderLayout.NORTH);
        wrapper.add(help, BorderLayout.CENTER);
        tab.add(wrapper, BorderLayout.CENTER);
        loadEmailFields();
        return tab;
    }

    private void loadEmailFields() {
        emailEnabled.setSelected(email.isEnabled());
        emailHost.setText(email.getHost());
        emailPort.setText(String.valueOf(email.getPort()));
        emailSecurity.setSelectedItem(email.getSecurity());
        emailUser.setText(email.getUsername());
        emailPassword.setText(email.getPassword());
        emailFromName.setText(email.getFromName());
    }

    private void saveEmail() throws ReservationException {
        if (!manager.isAdmin()) {
            throw new ReservationException("Only the Admin can change the e-mail settings.");
        }
        email.saveConfig(emailEnabled.isSelected(), emailHost.getText(), emailPort.getText(),
                (String) emailSecurity.getSelectedItem(), emailUser.getText(), new String(emailPassword.getPassword()),
                emailFromName.getText());
        UiStyle.showInfo(this, emailEnabled.isSelected()
                ? "Saved. Guests who gave an e-mail address will now receive real e-mails."
                : "Saved. Real e-mail sending is OFF (messages stay in the Outbox only).");
    }

    private void testEmail() throws ReservationException {
        saveEmail();
        String to = emailTestTo.getText().trim();
        if (to.isEmpty()) {
            throw new ReservationException("Please type the e-mail address where the test should be sent.");
        }
        String error = email.sendTest(to);
        if (error == null) {
            UiStyle.showInfo(this, "The test e-mail was sent to " + to + ". Check your inbox (and the spam folder).");
        } else {
            throw new ReservationException("The test e-mail failed:\n" + error);
        }
    }

    // =================== outbox ===================

    private JPanel buildOutboxTab() {
        JPanel tab = new JPanel(new BorderLayout(0, 10));
        tab.setBackground(UiStyle.CREAM);
        tab.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        outboxArea.setEditable(false);
        outboxArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        outboxArea.setLineWrap(true);
        outboxArea.setWrapStyleWord(true);
        JButton reload = UiStyle.button("Refresh", UiStyle.NAVY);
        reload.addActionListener(e -> loadOutbox());
        tab.add(UiStyle.buttonRow(UiStyle.label("<html>Messages the system prepared for guests. This program does not "
                + "connect to an SMS or e-mail service, so they are saved here.</html>"), reload), BorderLayout.NORTH);
        tab.add(new JScrollPane(outboxArea), BorderLayout.CENTER);
        return tab;
    }

    private void loadOutbox() {
        String text = manager.getFileManager().readText(OutboxNotifier.FILE_NAME);
        outboxArea.setText(text.isEmpty() ? "(No messages yet.)" : text);
        outboxArea.setCaretPosition(outboxArea.getDocument().getLength());
    }

    // =================== refreshing ===================

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        userModel.setRowCount(0);
        for (User user : manager.getUsers()) {
            userModel.addRow(new String[]{user.getUsername(), user.getRole()});
        }
        seasonModel.setRowCount(0);
        for (Season s : manager.getSeasons()) {
            seasonModel.addRow(new String[]{s.getName(), s.getStartDate().toString(), s.getEndDate().toString(),
                s.getPercent() + " %"});
        }
        if (!vatField.isFocusOwner() && !earlyField.isFocusOwner() && !lateField.isFocusOwner()) {
            vatField.setText(String.valueOf(manager.getVatPercent()));
            earlyField.setText(String.valueOf(manager.getEarlyFeePercent()));
            lateField.setText(String.valueOf(manager.getLateFeePercent()));
        }
        loadOutbox();
    }
}
