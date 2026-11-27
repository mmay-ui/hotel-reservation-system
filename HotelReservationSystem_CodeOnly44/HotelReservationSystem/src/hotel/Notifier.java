package hotel;

/**
 * INTERFACE: anything that can send a message to a guest (SMS or e-mail).
 *
 * This project only has OutboxNotifier, which writes every message to a log file.
 * To send REAL messages, write another class that implements this interface
 * (for example one that calls an SMS provider or an SMTP e-mail server) and give it to HotelManager.
 */
public interface Notifier {

    /**
     * @param channel   "SMS" or "EMAIL"
     * @param recipient phone number or e-mail address
     */
    void send(String channel, String recipient, String subject, String message);
}
