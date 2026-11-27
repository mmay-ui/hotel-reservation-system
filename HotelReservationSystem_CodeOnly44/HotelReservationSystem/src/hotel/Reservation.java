package hotel;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;

/**
 * Stores one booking and knows how to compute its whole bill.
 *
 * ENCAPSULATION : private fields + validated setters.
 * ABSTRACTION   : implements two interfaces (CsvRecord and Billable).
 * POLYMORPHISM  : overrides toCsv(), calculateTotal(), generateReceipt(), toString().
 *
 * The room rate, VAT and room charge are COPIED into the reservation when it is booked,
 * so changing a room's price later does not change old bills.
 *
 * BILL FORMULA:
 *   subtotal = room charge + extra charges
 *   discount = subtotal x discount%
 *   VAT      = (subtotal - discount) x VAT%
 *   TOTAL    = subtotal - discount + VAT
 *   BALANCE  = TOTAL - (deposits + payments - refunds)
 */
public class Reservation implements CsvRecord, Billable {

    // The four possible statuses of a reservation
    public static final String BOOKED = "Booked";
    public static final String CHECKED_IN = "Checked-In";
    public static final String CHECKED_OUT = "Checked-Out";
    public static final String CANCELLED = "Cancelled";

    private static final String[] ALL_STATUSES = {BOOKED, CHECKED_IN, CHECKED_OUT, CANCELLED};

    public static final String SOURCE_DESK = "Front Desk";
    public static final String SOURCE_ONLINE = "Online";

    /** Longest stay allowed (keeps bills sensible). */
    public static final int MAX_NIGHTS = 365;

    private String reservationId;
    private Guest guest;
    private int roomNumber;
    private double ratePerNight;
    private LocalDate checkInDate;
    private LocalDate checkOutDate;
    private String status;
    private int numGuests = 1;
    private double roomCharge;
    private double discountPercent = 0;
    private double vatPercent = 0;
    private String source = SOURCE_DESK;

    private final ArrayList<Payment> payments = new ArrayList<>();
    private final ArrayList<Charge> charges = new ArrayList<>();

    /** New reservations start as "Booked". */
    public Reservation(String reservationId, Guest guest, int roomNumber, double ratePerNight,
                       LocalDate checkInDate, LocalDate checkOutDate) {
        this(reservationId, guest, roomNumber, ratePerNight, checkInDate, checkOutDate, BOOKED);
    }

    public Reservation(String reservationId, Guest guest, int roomNumber, double ratePerNight,
                       LocalDate checkInDate, LocalDate checkOutDate, String status) {
        setReservationId(reservationId);
        setGuest(guest);
        setRoomNumber(roomNumber);
        setRatePerNight(ratePerNight);
        setDates(checkInDate, checkOutDate);
        setStatus(status);
        this.roomCharge = calculateTotal(ratePerNight, checkInDate, checkOutDate);
    }

    // ---------- getters and setters (with validation) ----------

    public String getReservationId() {
        return reservationId;
    }

    public final void setReservationId(String reservationId) {
        if (reservationId == null || !reservationId.trim().matches("RES-[0-9]{1,9}")) {
            throw new IllegalArgumentException("Reservation ID must look like RES-0001.");
        }
        this.reservationId = reservationId.trim();
    }

    public Guest getGuest() {
        return guest;
    }

    public final void setGuest(Guest guest) {
        if (guest == null) {
            throw new IllegalArgumentException("A reservation needs a guest.");
        }
        this.guest = guest;
    }

    public int getRoomNumber() {
        return roomNumber;
    }

    public final void setRoomNumber(int roomNumber) {
        if (roomNumber < 1) {
            throw new IllegalArgumentException("Invalid room number.");
        }
        this.roomNumber = roomNumber;
    }

    public double getRatePerNight() {
        return ratePerNight;
    }

    public final void setRatePerNight(double ratePerNight) {
        if (Double.isNaN(ratePerNight) || Double.isInfinite(ratePerNight) || ratePerNight <= 0) {
            throw new IllegalArgumentException("Rate per night must be greater than 0.");
        }
        this.ratePerNight = ratePerNight;
    }

    public LocalDate getCheckInDate() {
        return checkInDate;
    }

    public LocalDate getCheckOutDate() {
        return checkOutDate;
    }

    /** Both dates are checked together so the pair is always valid. */
    public final void setDates(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            throw new IllegalArgumentException("Check-in and check-out dates are required.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("Check-out date must be later than the check-in date.");
        }
        if (ChronoUnit.DAYS.between(checkIn, checkOut) > MAX_NIGHTS) {
            throw new IllegalArgumentException("A stay cannot be longer than " + MAX_NIGHTS + " nights.");
        }
        this.checkInDate = checkIn;
        this.checkOutDate = checkOut;
    }

    public String getStatus() {
        return status;
    }

    public final void setStatus(String status) {
        if (status != null) {
            for (String allowed : ALL_STATUSES) {
                if (allowed.equalsIgnoreCase(status.trim())) {
                    this.status = allowed;
                    return;
                }
            }
        }
        throw new IllegalArgumentException("Invalid reservation status.");
    }

    public int getNumGuests() {
        return numGuests;
    }

    public final void setNumGuests(int numGuests) {
        if (numGuests < 1 || numGuests > 20) {
            throw new IllegalArgumentException("Number of guests must be between 1 and 20.");
        }
        this.numGuests = numGuests;
    }

    public final void setRoomCharge(double roomCharge) {
        if (Double.isNaN(roomCharge) || Double.isInfinite(roomCharge) || roomCharge <= 0) {
            throw new IllegalArgumentException("Room charge must be greater than 0.");
        }
        this.roomCharge = round(roomCharge);
    }

    public double getDiscountPercent() {
        return discountPercent;
    }

    public final void setDiscountPercent(double percent) {
        if (Double.isNaN(percent) || percent < 0 || percent > 100) {
            throw new IllegalArgumentException("Discount must be between 0 and 100 percent.");
        }
        this.discountPercent = percent;
    }

    public double getVatPercent() {
        return vatPercent;
    }

    public final void setVatPercent(double percent) {
        if (Double.isNaN(percent) || percent < 0 || percent > 100) {
            throw new IllegalArgumentException("VAT must be between 0 and 100 percent.");
        }
        this.vatPercent = percent;
    }

    public String getSource() {
        return source;
    }

    public final void setSource(String source) {
        if (SOURCE_DESK.equalsIgnoreCase(source == null ? "" : source.trim())) {
            this.source = SOURCE_DESK;
        } else if (SOURCE_ONLINE.equalsIgnoreCase(source == null ? "" : source.trim())) {
            this.source = SOURCE_ONLINE;
        } else {
            throw new IllegalArgumentException("Booking source must be Front Desk or Online.");
        }
    }

    // ---------- payments and charges attached to this reservation ----------

    public void addPayment(Payment payment) {
        payments.add(payment);
    }

    public void addCharge(Charge charge) {
        charges.add(charge);
    }

    public boolean removeCharge(Charge charge) {
        return charges.remove(charge);
    }

    /** Returns copies so other classes cannot change our lists by accident. */
    public ArrayList<Payment> getPayments() {
        return new ArrayList<>(payments);
    }

    public ArrayList<Charge> getCharges() {
        return new ArrayList<>(charges);
    }

    // ---------- business helpers ----------

    public int getNights() {
        return (int) ChronoUnit.DAYS.between(checkInDate, checkOutDate);
    }

    /** A reservation is "active" while it still blocks the room (Booked or Checked-In). */
    public boolean isActive() {
        return status.equals(BOOKED) || status.equals(CHECKED_IN);
    }

    /**
     * Do two stays overlap? The check-out day is NOT counted, so a new guest may
     * check in on the same day the previous guest checks out.
     */
    public boolean overlaps(LocalDate otherCheckIn, LocalDate otherCheckOut) {
        return otherCheckIn.isBefore(checkOutDate) && checkInDate.isBefore(otherCheckOut);
    }

    /** Is this guest staying on the night of the given date? */
    public boolean coversNight(LocalDate date) {
        return !date.isBefore(checkInDate) && date.isBefore(checkOutDate);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** Static version used for "estimated total" before a reservation exists. */
    public static double calculateTotal(double rate, LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            throw new IllegalArgumentException("Check-in and check-out dates are required.");
        }
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (nights <= 0) {
            throw new IllegalArgumentException("Check-out date must be later than the check-in date.");
        }
        if (rate <= 0 || Double.isNaN(rate) || Double.isInfinite(rate)) {
            throw new IllegalArgumentException("Rate per night must be greater than 0.");
        }
        return round(nights * rate);
    }

    // ---------- the bill ----------

    /** Room charge only (seasonal prices already included). */
    @Override
    public double calculateTotal() {
        return roomCharge;
    }

    public double getExtrasTotal() {
        double sum = 0;
        for (Charge c : charges) {
            sum += c.getAmount();
        }
        return round(sum);
    }

    public double getSubtotal() {
        return round(roomCharge + getExtrasTotal());
    }

    public double getDiscountAmount() {
        return round(getSubtotal() * discountPercent / 100.0);
    }

    public double getVatAmount() {
        return round((getSubtotal() - getDiscountAmount()) * vatPercent / 100.0);
    }

    /** The final amount the guest must pay. */
    public double getGrandTotal() {
        return round(getSubtotal() - getDiscountAmount() + getVatAmount());
    }

    /** Deposits + payments - refunds. */
    public double getPaidTotal() {
        double sum = 0;
        for (Payment p : payments) {
            sum += p.getSignedAmount();
        }
        return round(sum);
    }

    /** Positive = guest still owes money. Negative = the hotel owes the guest a refund. */
    public double getBalance() {
        return round(getGrandTotal() - getPaidTotal());
    }

    @Override
    public String generateReceipt() {
        String line = "=============================================\n";
        StringBuilder sb = new StringBuilder();
        sb.append(line).append("              HOTEL RECEIPT\n").append(line);
        sb.append(String.format("Reservation ID : %s%n", reservationId));
        sb.append(String.format("Guest Name     : %s%n", guest.getName()));
        sb.append(String.format("Contact Number : %s%n", guest.getContactNumber()));
        if (!guest.getEmail().isEmpty()) {
            sb.append(String.format("E-mail         : %s%n", guest.getEmail()));
        }
        if (guest.hasIdDetails()) {
            sb.append(String.format("ID             : %s %s%n", guest.getIdType(), guest.getIdNumber()));
        }
        sb.append(String.format("Room Number    : %d%n", roomNumber));
        sb.append(String.format("Guests         : %d%n", numGuests));
        sb.append(String.format("Check-in Date  : %s%n", checkInDate));
        sb.append(String.format("Check-out Date : %s%n", checkOutDate));
        sb.append(String.format("Nights         : %d%n", getNights()));
        sb.append(String.format("Rate per Night : %s%n", Room.formatMoney(roomCharge / getNights())));
        sb.append("---------------------------------------------\n");
        sb.append(String.format("Room Charge    : %s%n", Room.formatMoney(roomCharge)));
        for (Charge c : charges) {
            sb.append(String.format("  %-13s: %s  (%s)%n", c.getCategory().replace(" Check-out Fee", " fee"),
                    Room.formatMoney(c.getAmount()), c.getDescription()));
        }
        sb.append(String.format("Subtotal       : %s%n", Room.formatMoney(getSubtotal())));
        if (discountPercent > 0) {
            sb.append(String.format("Discount (%.0f%%) : -%s%n", discountPercent, Room.formatMoney(getDiscountAmount())));
        }
        if (vatPercent > 0) {
            sb.append(String.format("VAT (%.0f%%)      : %s%n", vatPercent, Room.formatMoney(getVatAmount())));
        }
        sb.append("---------------------------------------------\n");
        sb.append(String.format("TOTAL AMOUNT   : %s%n", Room.formatMoney(getGrandTotal())));
        for (Payment p : payments) {
            sb.append(String.format("  %-8s %s: %s%s%n", p.getType(), p.getDate(),
                    (p.isRefund() ? "-" : "") + Room.formatMoney(p.getAmount()), " (" + p.getMethod() + ")"));
        }
        sb.append(String.format("Total Paid     : %s%n", Room.formatMoney(getPaidTotal())));
        double balance = getBalance();
        if (balance >= 0) {
            sb.append(String.format("BALANCE DUE    : %s%n", Room.formatMoney(balance)));
        } else {
            sb.append(String.format("REFUND DUE     : %s%n", Room.formatMoney(-balance)));
        }
        sb.append(String.format("Status         : %s%n", status));
        sb.append(line).append("      Thank you for staying with us!\n");
        return sb.toString();
    }

    // ---------- CsvRecord (interface) ----------

    @Override
    public String toCsv() {
        return reservationId + "," + guest.getName() + "," + guest.getContactNumber() + ","
                + roomNumber + "," + ratePerNight + "," + checkInDate + "," + checkOutDate + "," + status + ","
                + numGuests + "," + roomCharge + "," + discountPercent + "," + vatPercent + "," + source + ","
                + guest.getEmail() + "," + guest.getIdType() + "," + guest.getIdNumber();
    }

    /**
     * Converts one CSV line back into a Reservation. Throws IllegalArgumentException if bad.
     * Accepts the NEW format (16 fields) and the OLD format (8 fields).
     */
    public static Reservation fromCsv(String line) {
        String[] p = line.split(",", -1);
        if (p.length != 8 && p.length != 16) {
            throw new IllegalArgumentException("Expected 16 fields but found " + p.length + ".");
        }
        try {
            Guest guest = p.length == 16 ? new Guest(p[1], p[2], p[13], p[14], p[15]) : new Guest(p[1], p[2]);
            Reservation r = new Reservation(p[0], guest, Integer.parseInt(p[3].trim()),
                    Double.parseDouble(p[4].trim()), LocalDate.parse(p[5].trim()), LocalDate.parse(p[6].trim()), p[7]);
            if (p.length == 16) {
                r.setNumGuests(Integer.parseInt(p[8].trim()));
                r.setRoomCharge(Double.parseDouble(p[9].trim()));
                r.setDiscountPercent(Double.parseDouble(p[10].trim()));
                r.setVatPercent(Double.parseDouble(p[11].trim()));
                r.setSource(p[12]);
            }
            return r;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("A number in this line is not valid.");
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("A date is not in the format yyyy-MM-dd.");
        }
    }

    @Override
    public String toString() {
        return reservationId + " - " + guest.getName() + " - Room " + roomNumber + " (" + status + ")";
    }
}
