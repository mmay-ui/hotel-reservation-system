package hotel;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** A guest who wants a room that is full. When a room becomes free, the hotel can notify or book them. */
public class WaitlistEntry implements CsvRecord {

    public static final String WAITING = "Waiting";
    public static final String NOTIFIED = "Notified";
    public static final String BOOKED = "Booked";
    public static final String REMOVED = "Removed";
    private static final String[] STATUSES = {WAITING, NOTIFIED, BOOKED, REMOVED};

    /** "Any" means the guest accepts any room type. */
    public static final String ANY_TYPE = "Any";

    private String id;
    private Guest guest;
    private String roomType;
    private LocalDate checkIn;
    private LocalDate checkOut;
    private int numGuests;
    private String status;
    private LocalDate createdOn;

    public WaitlistEntry(String id, Guest guest, String roomType, LocalDate checkIn, LocalDate checkOut,
                         int numGuests, String status, LocalDate createdOn) {
        if (id == null || !id.trim().matches("WL-[0-9]{1,9}")) {
            throw new IllegalArgumentException("Waitlist ID must look like WL-0001.");
        }
        if (guest == null) {
            throw new IllegalArgumentException("A waitlist entry needs a guest.");
        }
        this.id = id.trim();
        this.guest = guest;
        this.roomType = matchType(roomType);
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("Check-out date must be later than the check-in date.");
        }
        if (numGuests < 1 || numGuests > 20) {
            throw new IllegalArgumentException("Number of guests must be between 1 and 20.");
        }
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.numGuests = numGuests;
        setStatus(status);
        this.createdOn = createdOn == null ? LocalDate.now() : createdOn;
    }

    private static String matchType(String type) {
        String value = type == null ? "" : type.trim();
        if (ANY_TYPE.equalsIgnoreCase(value)) {
            return ANY_TYPE;
        }
        for (String t : Room.ROOM_TYPES) {
            if (t.equalsIgnoreCase(value)) {
                return t;
            }
        }
        throw new IllegalArgumentException("Room type must be Any or one of: " + String.join(", ", Room.ROOM_TYPES) + ".");
    }

    public String getId() {
        return id;
    }

    public Guest getGuest() {
        return guest;
    }

    public String getRoomType() {
        return roomType;
    }

    public LocalDate getCheckIn() {
        return checkIn;
    }

    public LocalDate getCheckOut() {
        return checkOut;
    }

    public int getNumGuests() {
        return numGuests;
    }

    public String getStatus() {
        return status;
    }

    public LocalDate getCreatedOn() {
        return createdOn;
    }

    public final void setStatus(String status) {
        for (String s : STATUSES) {
            if (s.equalsIgnoreCase(status == null ? "" : status.trim())) {
                this.status = s;
                return;
            }
        }
        throw new IllegalArgumentException("Invalid waitlist status.");
    }

    /** Still looking for a room? (Waiting or Notified) */
    public boolean isOpen() {
        return status.equals(WAITING) || status.equals(NOTIFIED);
    }

    @Override
    public String toCsv() {
        return id + "," + guest.getName() + "," + guest.getContactNumber() + "," + guest.getEmail() + ","
                + roomType + "," + checkIn + "," + checkOut + "," + numGuests + "," + status + "," + createdOn;
    }

    public static WaitlistEntry fromCsv(String line) {
        String[] p = line.split(",", -1);
        if (p.length != 10) {
            throw new IllegalArgumentException("Expected 10 fields but found " + p.length + ".");
        }
        try {
            Guest guest = new Guest(p[1], p[2], p[3], "", "");
            return new WaitlistEntry(p[0], guest, p[4], LocalDate.parse(p[5].trim()), LocalDate.parse(p[6].trim()),
                    Integer.parseInt(p[7].trim()), p[8], LocalDate.parse(p[9].trim()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Number of guests is not valid.");
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("A date is not in the format yyyy-MM-dd.");
        }
    }
}
