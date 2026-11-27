package hotel;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/** One money transaction of a reservation: a deposit, a payment, or a refund. */
public class Payment implements CsvRecord {

    public static final String DEPOSIT = "Deposit";
    public static final String PAYMENT = "Payment";
    public static final String REFUND = "Refund";
    public static final String[] TYPES = {DEPOSIT, PAYMENT, REFUND};
    public static final String[] METHODS = {"Cash", "GCash", "Maya", "Credit/Debit Card", "Bank Transfer"};

    private String reservationId;
    private String type;
    private double amount;
    private String method;
    private LocalDateTime dateTime;
    private String recordedBy;
    private String note;

    public Payment(String reservationId, String type, double amount, String method,
                   LocalDateTime dateTime, String recordedBy, String note) {
        if (reservationId == null || !reservationId.trim().matches("RES-[0-9]{1,9}")) {
            throw new IllegalArgumentException("Payment needs a valid reservation ID.");
        }
        this.reservationId = reservationId.trim();
        this.type = match(TYPES, type, "Payment type must be Deposit, Payment or Refund.");
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0 || amount > 10000000) {
            throw new IllegalArgumentException("Amount must be greater than 0.");
        }
        this.amount = Math.round(amount * 100.0) / 100.0;
        this.method = match(METHODS, method, "Payment method is not valid.");
        if (dateTime == null) {
            throw new IllegalArgumentException("Payment date is required.");
        }
        this.dateTime = dateTime.withNano(0);
        this.recordedBy = recordedBy == null || recordedBy.trim().isEmpty() ? "system" : recordedBy.trim();
        this.note = note == null ? "" : note.replace(',', ' ').replaceAll("[\\r\\n]+", " ").trim();
        if (this.note.length() > 80) {
            throw new IllegalArgumentException("Note may not be longer than 80 characters.");
        }
    }

    private static String match(String[] allowed, String value, String error) {
        for (String a : allowed) {
            if (a.equalsIgnoreCase(value == null ? "" : value.trim())) {
                return a;
            }
        }
        throw new IllegalArgumentException(error);
    }

    public String getReservationId() {
        return reservationId;
    }

    public String getType() {
        return type;
    }

    public double getAmount() {
        return amount;
    }

    public String getMethod() {
        return method;
    }

    public LocalDateTime getDateTime() {
        return dateTime;
    }

    public LocalDate getDate() {
        return dateTime.toLocalDate();
    }

    public String getRecordedBy() {
        return recordedBy;
    }

    public String getNote() {
        return note;
    }

    public boolean isRefund() {
        return type.equals(REFUND);
    }

    /** Money received is positive; a refund is negative. */
    public double getSignedAmount() {
        return isRefund() ? -amount : amount;
    }

    @Override
    public String toCsv() {
        return reservationId + "," + type + "," + amount + "," + method + "," + dateTime + ","
                + recordedBy + "," + note;
    }

    public static Payment fromCsv(String line) {
        String[] p = line.split(",", -1);
        if (p.length != 7) {
            throw new IllegalArgumentException("Expected 7 fields but found " + p.length + ".");
        }
        try {
            return new Payment(p[0], p[1], Double.parseDouble(p[2].trim()), p[3],
                    LocalDateTime.parse(p[4].trim()), p[5], p[6]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Amount is not a valid number.");
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Date and time are not valid.");
        }
    }
}
