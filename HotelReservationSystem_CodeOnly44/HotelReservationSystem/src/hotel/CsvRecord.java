package hotel;

/**
 * INTERFACE (Abstraction + Polymorphism)
 *
 * Anything that can be saved as ONE line in a CSV file must implement this.
 * Room and Reservation both implement it, so FileManager can save either one
 * by simply calling toCsv() - it does not need to know which class it is.
 */
public interface CsvRecord {

    /** @return one CSV line (fields separated by commas, no line break). */
    String toCsv();
}
