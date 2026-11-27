package hotel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLSocketFactory;

/**
 * A Notifier that sends REAL e-mails through an SMTP server (Gmail, Outlook, ...).
 *
 * - It uses only the JDK (sockets), so no extra library is needed.
 * - SMS is NOT sent (an SMS needs a paid provider); SMS lines are only written to outbox.log.
 * - Every message is also written to outbox.log, with the result (SENT or FAILED).
 * - E-mails are sent on a background thread, so the screen never freezes and a failed e-mail
 *   never stops a booking.
 * - The settings are saved in data/email.properties.
 */
public class EmailNotifier implements Notifier {

    public static final String CONFIG_FILE = "email.properties";
    public static final String SSL = "SSL";
    public static final String STARTTLS = "STARTTLS";
    public static final String NONE = "NONE";
    public static final String[] SECURITY_CHOICES = {SSL, STARTTLS, NONE};

    private final FileManager fileManager;
    private final OutboxNotifier outbox;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "email-sender");
        t.setDaemon(true); // does not keep the program open
        return t;
    });

    private volatile boolean enabled;
    private volatile String host = "smtp.gmail.com";
    private volatile int port = 465;
    private volatile String security = SSL;
    private volatile String username = "";
    private volatile String password = "";
    private volatile String fromName = "Hotel Reservation System";

    public EmailNotifier(FileManager fileManager) {
        this.fileManager = fileManager;
        this.outbox = new OutboxNotifier(fileManager);
        loadConfig();
    }

    // ===================== settings =====================

    private void loadConfig() {
        Properties p = fileManager.loadProps(CONFIG_FILE);
        enabled = "true".equals(p.getProperty("enabled", "false"));
        host = p.getProperty("host", host);
        try {
            port = Integer.parseInt(p.getProperty("port", String.valueOf(port)).trim());
        } catch (NumberFormatException e) {
            port = 465;
        }
        security = p.getProperty("security", security);
        username = p.getProperty("username", "");
        password = p.getProperty("password", "");
        fromName = p.getProperty("fromName", fromName);
    }

    /** Validates and saves the e-mail settings. */
    public void saveConfig(boolean enable, String host, String portText, String security, String username,
                           String password, String fromName) throws ReservationException {
        int newPort;
        try {
            newPort = Integer.parseInt(portText.trim());
        } catch (NumberFormatException e) {
            throw new ReservationException("The port must be a number (for example 465 or 587).");
        }
        if (newPort < 1 || newPort > 65535) {
            throw new ReservationException("The port must be between 1 and 65535.");
        }
        if (host == null || host.trim().isEmpty()) {
            throw new ReservationException("Please enter the SMTP server, for example smtp.gmail.com.");
        }
        if (enable && !NONE.equals(security) && (username.trim().isEmpty() || password.isEmpty())) {
            throw new ReservationException("Please enter your e-mail address and password (app password).");
        }
        Properties p = new Properties();
        p.setProperty("enabled", String.valueOf(enable));
        p.setProperty("host", host.trim());
        p.setProperty("port", String.valueOf(newPort));
        p.setProperty("security", security);
        p.setProperty("username", username.trim());
        p.setProperty("password", password);
        p.setProperty("fromName", fromName.trim().isEmpty() ? "Hotel Reservation System" : fromName.trim());
        try {
            fileManager.saveProps(CONFIG_FILE, p, "E-mail settings (keep this file private - it contains a password)");
        } catch (IOException e) {
            throw new ReservationException("The e-mail settings could not be saved: " + e.getMessage());
        }
        loadConfig();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getSecurity() {
        return security;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getFromName() {
        return fromName;
    }

    // ===================== Notifier =====================

    @Override
    public void send(String channel, String recipient, String subject, String message) {
        outbox.send(channel, recipient, subject, message); // always keep a copy in the log
        if (!"EMAIL".equals(channel) || !enabled) {
            return;
        }
        worker.submit(() -> {
            String error = deliver(recipient, subject, message);
            fileManager.appendLine(OutboxNotifier.FILE_NAME, LocalDateTime.now().withNano(0) + " | EMAIL result to "
                    + recipient + " | " + (error == null ? "SENT" : "FAILED: " + error));
        });
    }

    /** Sends one test e-mail right now. Returns null if it worked, or the error text. */
    public String sendTest(String recipient) {
        return deliver(recipient, "Test e-mail from the Hotel Reservation System",
                "This is a test message. Your e-mail settings work.");
    }

    /** Stops the background thread after the queued e-mails are sent (used by tests). */
    public void shutdownAndWait() throws InterruptedException {
        worker.shutdown();
        worker.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS);
    }

    // ===================== SMTP =====================

    private String deliver(String to, String subject, String body) {
        try {
            smtpSend(to, subject, body);
            return null;
        } catch (IOException | RuntimeException e) {
            String text = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return text.length() > 200 ? text.substring(0, 200) : text;
        }
    }

    private static String clean(String text) {
        return text.replaceAll("[\\r\\n]+", " ").trim();
    }

    private void smtpSend(String toRaw, String subjectRaw, String body) throws IOException {
        String to = clean(toRaw);
        if (!to.matches("[^@\\s<>]+@[^@\\s<>]+\\.[^@\\s<>]+") && !to.matches("[^@\\s<>]+@localhost")) {
            throw new IOException("Invalid e-mail address: " + to);
        }
        String fromAddress = username.contains("@") ? username : "hotel@localhost";
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 10000);
        socket.setSoTimeout(15000);
        try {
            if (SSL.equals(security)) {
                socket = ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(socket, host, port, true);
            }
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), false);
            expect(in, 220);
            command(out, in, "EHLO hotel-reservation", 250);
            if (STARTTLS.equals(security)) {
                command(out, in, "STARTTLS", 220);
                socket = ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(socket, host, port, true);
                in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), false);
                command(out, in, "EHLO hotel-reservation", 250);
            }
            if (!username.isEmpty()) {
                command(out, in, "AUTH LOGIN", 334);
                command(out, in, b64(username), 334);
                command(out, in, b64(password), 235);
            }
            command(out, in, "MAIL FROM:<" + fromAddress + ">", 250);
            command(out, in, "RCPT TO:<" + to + ">", 250);
            command(out, in, "DATA", 354);

            StringBuilder msg = new StringBuilder();
            msg.append("From: =?UTF-8?B?").append(b64(fromName)).append("?= <").append(fromAddress).append(">\r\n");
            msg.append("To: <").append(to).append(">\r\n");
            msg.append("Subject: =?UTF-8?B?").append(b64(clean(subjectRaw))).append("?=\r\n");
            msg.append("Date: ").append(DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now())).append("\r\n");
            msg.append("MIME-Version: 1.0\r\n");
            msg.append("Content-Type: text/plain; charset=UTF-8\r\n");
            msg.append("Content-Transfer-Encoding: base64\r\n\r\n");
            msg.append(Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII))
                    .encodeToString(body.getBytes(StandardCharsets.UTF_8))).append("\r\n.");
            command(out, in, msg.toString(), 250);
            out.print("QUIT\r\n");
            out.flush();
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                // nothing to do
            }
        }
    }

    private static String b64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private static void command(PrintWriter out, BufferedReader in, String line, int expectedCode) throws IOException {
        out.print(line + "\r\n");
        out.flush();
        expect(in, expectedCode);
    }

    /** Reads one (possibly multi-line) SMTP reply and checks its 3-digit code. */
    private static void expect(BufferedReader in, int expectedCode) throws IOException {
        String line;
        String last = "";
        do {
            line = in.readLine();
            if (line == null) {
                throw new IOException("The e-mail server closed the connection.");
            }
            last = line;
        } while (line.length() > 3 && line.charAt(3) == '-');
        if (!last.startsWith(String.valueOf(expectedCode))) {
            throw new IOException("Server said: " + last);
        }
    }
}
