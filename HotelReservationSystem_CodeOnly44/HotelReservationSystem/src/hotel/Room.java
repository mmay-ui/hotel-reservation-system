package hotel;

/**
 * Stores one hotel room, including its details (floor, beds, amenities, photo)
 * and its housekeeping status.
 *
 * ENCAPSULATION: all fields are private; setters validate the data.
 * POLYMORPHISM: implements CsvRecord (toCsv) and overrides toString().
 *
 * "occupied" is NOT saved in the file. It is worked out when the program starts
 * (a room is occupied while a guest is Checked-In).
 */
public class Room implements CsvRecord {

    /** Allowed room types. */
    public static final String[] ROOM_TYPES = {"Single", "Double", "Deluxe", "Family", "Suite", "Presidential Suite"};

    /** Housekeeping statuses. */
    public static final String HK_CLEAN = "Clean";
    public static final String HK_DIRTY = "Needs Cleaning";
    public static final String HK_MAINT = "Under Maintenance";
    public static final String[] HOUSEKEEPING = {HK_CLEAN, HK_DIRTY, HK_MAINT};

    /** Philippine peso sign (written as a unicode escape so it compiles on any computer). */
    public static final String CURRENCY = "₱";

    private int roomNumber;
    private String roomType;
    private double pricePerNight;
    private String housekeeping;
    private int floor;
    private int bedCount;
    private int maxGuests;
    private String amenities;   // example: "WiFi; TV; Aircon"
    private String photo;       // file name inside data/photos, or "" for none
    private boolean occupied;   // not saved

    /** New rooms are clean, with default details for their type. */
    public Room(int roomNumber, String roomType, double pricePerNight) {
        this(roomNumber, roomType, pricePerNight, true);
    }

    /** Older constructor: available=false means "out of service" (under maintenance). */
    public Room(int roomNumber, String roomType, double pricePerNight, boolean available) {
        this(roomNumber, roomType, pricePerNight, available ? HK_CLEAN : HK_MAINT,
                Math.max(0, roomNumber / 100), defaultBeds(roomType), defaultMaxGuests(roomType), "", "");
    }

    public Room(int roomNumber, String roomType, double pricePerNight, String housekeeping,
                int floor, int bedCount, int maxGuests, String amenities, String photo) {
        setRoomNumber(roomNumber);
        setRoomType(roomType);
        setPricePerNight(pricePerNight);
        setHousekeeping(housekeeping);
        setFloor(floor);
        setBedCount(bedCount);
        setMaxGuests(maxGuests);
        setAmenities(amenities);
        setPhoto(photo);
    }

    public static int defaultBeds(String type) {
        if ("Single".equalsIgnoreCase(type)) {
            return 1;
        }
        return "Family".equalsIgnoreCase(type) || "Presidential Suite".equalsIgnoreCase(type) ? 3 : 2;
    }

    public static int defaultMaxGuests(String type) {
        if ("Single".equalsIgnoreCase(type)) {
            return 2;
        }
        return "Family".equalsIgnoreCase(type) || "Presidential Suite".equalsIgnoreCase(type) ? 6 : 4;
    }

    // ---------- getters and setters (with validation) ----------

    public int getRoomNumber() {
        return roomNumber;
    }

    public final void setRoomNumber(int roomNumber) {
        if (roomNumber < 1 || roomNumber > 9999) {
            throw new IllegalArgumentException("Room number must be between 1 and 9999.");
        }
        this.roomNumber = roomNumber;
    }

    public String getRoomType() {
        return roomType;
    }

    public final void setRoomType(String roomType) {
        if (roomType == null || roomType.trim().isEmpty()) {
            throw new IllegalArgumentException("Room type is required.");
        }
        for (String allowed : ROOM_TYPES) {
            if (allowed.equalsIgnoreCase(roomType.trim())) {
                this.roomType = allowed; // store with the correct capitalization
                return;
            }
        }
        throw new IllegalArgumentException("Room type must be one of: " + String.join(", ", ROOM_TYPES) + ".");
    }

    public double getPricePerNight() {
        return pricePerNight;
    }

    public final void setPricePerNight(double pricePerNight) {
        if (Double.isNaN(pricePerNight) || Double.isInfinite(pricePerNight)
                || pricePerNight <= 0 || pricePerNight > 1000000) {
            throw new IllegalArgumentException(
                    "Price per night must be greater than 0 and not more than 1,000,000.");
        }
        this.pricePerNight = pricePerNight;
    }

    public String getHousekeeping() {
        return housekeeping;
    }

    public final void setHousekeeping(String status) {
        for (String allowed : HOUSEKEEPING) {
            if (allowed.equalsIgnoreCase(status == null ? "" : status.trim())) {
                this.housekeeping = allowed;
                return;
            }
        }
        throw new IllegalArgumentException("Housekeeping status must be Clean, Needs Cleaning or Under Maintenance.");
    }

    public int getFloor() {
        return floor;
    }

    public final void setFloor(int floor) {
        if (floor < 0 || floor > 100) {
            throw new IllegalArgumentException("Floor must be between 0 and 100.");
        }
        this.floor = floor;
    }

    public int getBedCount() {
        return bedCount;
    }

    public final void setBedCount(int bedCount) {
        if (bedCount < 1 || bedCount > 10) {
            throw new IllegalArgumentException("Number of beds must be between 1 and 10.");
        }
        this.bedCount = bedCount;
    }

    public int getMaxGuests() {
        return maxGuests;
    }

    public final void setMaxGuests(int maxGuests) {
        if (maxGuests < 1 || maxGuests > 20) {
            throw new IllegalArgumentException("Maximum guests must be between 1 and 20.");
        }
        this.maxGuests = maxGuests;
    }

    public String getAmenities() {
        return amenities;
    }

    /** Commas are turned into semicolons so the CSV file stays safe. */
    public final void setAmenities(String amenities) {
        String cleaned = amenities == null ? "" : amenities.replace(',', ';').replaceAll("[\\r\\n]+", " ").trim();
        if (cleaned.length() > 150) {
            throw new IllegalArgumentException("Amenities may not be longer than 150 characters.");
        }
        this.amenities = cleaned;
    }

    public String getPhoto() {
        return photo;
    }

    public final void setPhoto(String photo) {
        String cleaned = photo == null ? "" : photo.trim();
        if (!cleaned.matches("[A-Za-z0-9._-]{0,100}") || cleaned.contains("..")) {
            throw new IllegalArgumentException("Photo file name is not valid.");
        }
        this.photo = cleaned;
    }

    public boolean isOccupied() {
        return occupied;
    }

    public void setOccupied(boolean occupied) {
        this.occupied = occupied;
    }

    /** A room can be used when it is not occupied and not under maintenance. */
    public boolean isAvailable() {
        return !occupied && !housekeeping.equals(HK_MAINT);
    }

    public String getStatusText() {
        if (occupied) {
            return "Occupied";
        }
        if (housekeeping.equals(HK_CLEAN)) {
            return "Available";
        }
        return housekeeping;
    }

    // ---------- helpers ----------

    /** Formats money like the peso sign followed by 1,500.00 */
    public static String formatMoney(double amount) {
        return CURRENCY + String.format("%,.2f", amount);
    }

    /**
     * Converts one CSV line back into a Room. Throws IllegalArgumentException if the line is bad.
     * Accepts the NEW format (9 fields) and the OLD format (4 fields) so old files still load.
     */
    public static Room fromCsv(String line) {
        String[] p = line.split(",", -1);
        try {
            if (p.length == 4) {
                String availableText = p[3].trim();
                if (!availableText.equals("true") && !availableText.equals("false")) {
                    throw new IllegalArgumentException("Availability must be true or false.");
                }
                return new Room(Integer.parseInt(p[0].trim()), p[1], Double.parseDouble(p[2].trim()),
                        Boolean.parseBoolean(availableText));
            }
            if (p.length == 9) {
                return new Room(Integer.parseInt(p[0].trim()), p[1], Double.parseDouble(p[2].trim()), p[3],
                        Integer.parseInt(p[4].trim()), Integer.parseInt(p[5].trim()),
                        Integer.parseInt(p[6].trim()), p[7], p[8]);
            }
            throw new IllegalArgumentException("Expected 9 fields but found " + p.length + ".");
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("A number in this line is not valid.");
        }
    }

    // ---------- polymorphism: overriding / interface methods ----------

    @Override
    public String toCsv() {
        return roomNumber + "," + roomType + "," + pricePerNight + "," + housekeeping + "," + floor + ","
                + bedCount + "," + maxGuests + "," + amenities + "," + photo;
    }

    /** Also used by the room drop-down list in the booking form. */
    @Override
    public String toString() {
        return "Room " + roomNumber + " - " + roomType + " - " + formatMoney(pricePerNight) + "/night"
                + (housekeeping.equals(HK_MAINT) ? " [Under Maintenance]" : "");
    }
}
