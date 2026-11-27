package hotel;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/** An extra item added to a guest's bill (food, laundry, minibar, or a check-out fee). */
public class Charge implements CsvRecord {

    public static final String LATE_FEE = "Late Check-out Fee";
    public static final String EARLY_FEE = "Early Check-out Fee";

    /** Categories a receptionist may choose. */
    public static final String[] CATEGORIES = {"Food", "Laundry", "Minibar", "Other"};

    private String reservationId;
    private String category;
    private String description;
    private double amount;
    private LocalDateTime dateTime;
    private String recordedBy;

    public Charge(String reservationId, String category, String description, double amount,
                  LocalDateTime dateTime, String recordedBy) {
        if (reservationId == null || !reservationId.trim().matches("RES-[0-9]{1,9}")) {
            throw new IllegalArgumentException("Charge needs a valid reservation ID.");
        }
        this.reservationId = reservationId.trim();
        this.category = matchCategory(category);
        String cleaned = description == null ? "" : description.replace(',', ' ').replaceAll("[\\r\\n]+", " ").trim();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Please enter a description of the charge.");
        }
        if (cleaned.length() > 60) {
            throw new IllegalArgumentException("Description may not be longer than 60 characters.");
        }
        this.description = cleaned;
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0 || amount > 1000000) {
            throw new IllegalArgumentException("Charge amount must be greater than 0 and not more than 1,000,000.");
        }
        this.amount = Math.round(amount * 100.0) / 100.0;
        if (dateTime == null) {
            throw new IllegalArgumentException("Charge date is required.");
        }
        this.dateTime = dateTime.withNano(0);
        this.recordedBy = recordedBy == null || recordedBy.trim().isEmpty() ? "system" : recordedBy.trim();
    }

    private static String matchCategory(String category) {
        String value = category == null ? "" : category.trim();
        for (String c : CATEGORIES) {
            if (c.equalsIgnoreCase(value)) {
                return c;
            }
        }
        if (LATE_FEE.equalsIgnoreCase(value)) {
            return LATE_FEE;
        }
        if (EARLY_FEE.equalsIgnoreCase(value)) {
            return EARLY_FEE;
        }
        throw new IllegalArgumentException("Charge category is not valid.");
    }

    public String getReservationId() {
        return reservationId;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public double getAmount() {
        return amount;
    }

    public LocalDateTime getDateTime() {
        return dateTime;
    }

    public String getRecordedBy() {
        return recordedBy;
    }

    @Override
    public String toCsv() {
        return reservationId + "," + category + "," + description + "," + amount + "," + dateTime + "," + recordedBy;
    }

    public static Charge fromCsv(String line) {
        String[] p = line.split(",", -1);
        if (p.length != 6) {
            throw new IllegalArgumentException("Expected 6 fields but found " + p.length + ".");
        }
        try {
            return new Charge(p[0], p[1], p[2], Double.parseDouble(p[3].trim()),
                    LocalDateTime.parse(p[4].trim()), p[5]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Amount is not a valid number.");
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Date and time are not valid.");
        }
    }
}
