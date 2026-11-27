package hotel;

/**
 * CUSTOM EXCEPTION (Exception Handling)
 *
 * Thrown whenever a hotel business rule is broken, for example:
 *  - duplicate room number
 *  - overlapping reservation
 *  - invalid check-in / check-out
 *
 * It extends Exception (a "checked" exception), so Java FORCES the caller
 * to use try-catch. The GUI catches it and shows the message in a JOptionPane.
 */
public class ReservationException extends Exception {

    private static final long serialVersionUID = 1L;

    public ReservationException(String message) {
        super(message);
    }
}
