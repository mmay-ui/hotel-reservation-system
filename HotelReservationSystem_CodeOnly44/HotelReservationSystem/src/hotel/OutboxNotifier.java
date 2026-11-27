package hotel;

import java.time.LocalDateTime;

/**
 * A Notifier that does NOT contact the internet. It writes each SMS / e-mail it WOULD send
 * into data/outbox.log, so staff (and your instructor) can see exactly what guests receive.
 */
public class OutboxNotifier implements Notifier {

    public static final String FILE_NAME = "outbox.log";

    private final FileManager fileManager;

    public OutboxNotifier(FileManager fileManager) {
        this.fileManager = fileManager;
    }

    @Override
    public void send(String channel, String recipient, String subject, String message) {
        String text = message.replaceAll("[\\r\\n]+", " ");
        fileManager.appendLine(FILE_NAME, LocalDateTime.now().withNano(0) + " | " + channel + " to " + recipient
                + " | " + subject + " | " + text);
    }
}
