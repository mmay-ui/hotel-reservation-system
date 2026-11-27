package hotel;

/**
 * INTERFACE (Abstraction + Polymorphism)
 *
 * Anything that can produce a bill implements this interface.
 * Reservation is the class that implements it in this project.
 */
public interface Billable {

    /** @return the total amount to pay (always greater than 0). */
    double calculateTotal();

    /** @return a printable receipt as plain text. */
    String generateReceipt();
}
