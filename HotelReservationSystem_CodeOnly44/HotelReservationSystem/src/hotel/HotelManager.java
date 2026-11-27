package hotel;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Properties;
import javax.imageio.ImageIO;

/**
 * The "brain" of the system. All business rules live here, NOT in the GUI.
 *
 * COLLECTIONS:
 *   ArrayList<Room>, ArrayList<Reservation>, ArrayList<User>, ArrayList<Payment>,
 *   ArrayList<Charge>, ArrayList<Season>, ArrayList<WaitlistEntry>
 *   HashMap<String, Guest>   - guests (so the same guest is reused, not duplicated)
 *
 * Every method that changes data saves to the files right away.
 * Business-rule errors are reported with ReservationException.
 *
 * All public methods are "synchronized": the desktop window and the online booking
 * website can use the manager at the same time, but only one of them at a moment.
 */
public class HotelManager {

    public static final String[] ROOM_SORT_OPTIONS =
            {"Room Number", "Price (Low to High)", "Price (High to Low)"};
    public static final String[] RESERVATION_SORT_OPTIONS =
            {"Reservation ID", "Check-in Date", "Guest Name", "Room Number"};

    private final ArrayList<Room> rooms = new ArrayList<>();
    private final ArrayList<Reservation> reservations = new ArrayList<>();
    private final HashMap<String, Guest> guests = new HashMap<>();
    private final ArrayList<User> users = new ArrayList<>();
    private final ArrayList<Payment> payments = new ArrayList<>();
    private final ArrayList<Charge> charges = new ArrayList<>();
    private final ArrayList<Season> seasons = new ArrayList<>();
    private final ArrayList<WaitlistEntry> waitlist = new ArrayList<>();
    private final ArrayList<String> loadWarnings = new ArrayList<>();

    private final FileManager fileManager;
    private Notifier notifier;
    private int nextReservationNumber = 1;
    private int nextWaitlistNumber = 1;
    private User currentUser;
    private long version = 0; // goes up on every change, so the GUI knows when to refresh

    // settings (saved in settings.properties)
    private double vatPercent = 12;
    private double earlyFeePercent = 50;
    private double lateFeePercent = 100;

    public HotelManager(FileManager fileManager) {
        this.fileManager = fileManager;
        this.notifier = new OutboxNotifier(fileManager);
    }

    /** Lets you plug in another way of sending messages (real SMS or e-mail). */
    public synchronized void setNotifier(Notifier notifier) {
        this.notifier = notifier;
    }

    // =====================================================================
    //  LOADING AND SAVING
    // =====================================================================

    /** Loads everything from the files. Bad data is skipped and reported. */
    public synchronized void loadData() {
        rooms.clear();
        reservations.clear();
        guests.clear();
        users.clear();
        payments.clear();
        charges.clear();
        seasons.clear();
        waitlist.clear();
        loadWarnings.clear();
        currentUser = null;

        Properties props = fileManager.loadSettings();
        vatPercent = readSetting(props, "vatPercent", 12, 100);
        earlyFeePercent = readSetting(props, "earlyFeePercent", 50, 100);
        lateFeePercent = readSetting(props, "lateFeePercent", 100, 300);

        for (Room room : fileManager.loadRooms(loadWarnings)) {
            if (findRoom(room.getRoomNumber()) != null) {
                loadWarnings.add("Duplicate room number " + room.getRoomNumber() + " in the file was skipped.");
            } else {
                rooms.add(room);
            }
        }

        for (User user : fileManager.loadRecords(FileManager.USERS, "username", User::fromCsv, loadWarnings)) {
            if (findUser(user.getUsername()) != null) {
                loadWarnings.add("Duplicate user " + user.getUsername() + " was skipped.");
            } else {
                users.add(user);
            }
        }
        if (users.isEmpty()) { // first run (or users.csv was deleted): create the default accounts
            users.add(new User("admin", "admin123", User.ADMIN));
            users.add(new User("reception", "reception123", User.RECEPTIONIST));
        }

        for (Season season : fileManager.loadRecords(FileManager.SEASONS, "name", Season::fromCsv, loadWarnings)) {
            boolean overlap = false;
            for (Season existing : seasons) {
                overlap = overlap || existing.overlaps(season);
            }
            if (overlap) {
                loadWarnings.add("Season " + season.getName() + " overlaps another season. It was skipped.");
            } else {
                seasons.add(season);
            }
        }

        int highestNumber = 0;
        for (Reservation res : fileManager.loadReservations(loadWarnings)) {
            Room room = findRoom(res.getRoomNumber());
            if (findReservation(res.getReservationId()) != null) {
                loadWarnings.add("Duplicate reservation " + res.getReservationId() + " was skipped.");
            } else if (room == null) {
                loadWarnings.add("Reservation " + res.getReservationId() + " uses room "
                        + res.getRoomNumber() + " which does not exist. It was skipped.");
            } else if (res.isActive() && findConflict(res.getRoomNumber(),
                    res.getCheckInDate(), res.getCheckOutDate(), null) != null) {
                loadWarnings.add("Reservation " + res.getReservationId()
                        + " overlaps another booking. It was skipped.");
            } else {
                res.setGuest(canonicalGuest(res.getGuest()));
                reservations.add(res);
                highestNumber = Math.max(highestNumber, numberFromId(res.getReservationId()));
                if (res.getStatus().equals(Reservation.CHECKED_IN)) {
                    room.setOccupied(true); // a checked-in guest occupies the room
                }
            }
        }
        nextReservationNumber = highestNumber + 1; // keeps IDs unique after a restart

        for (Payment p : fileManager.loadRecords(FileManager.PAYMENTS, "reservationId", Payment::fromCsv, loadWarnings)) {
            Reservation res = findReservation(p.getReservationId());
            if (res == null) {
                loadWarnings.add("A payment for unknown reservation " + p.getReservationId() + " was skipped.");
            } else {
                payments.add(p);
                res.addPayment(p);
            }
        }
        for (Charge c : fileManager.loadRecords(FileManager.CHARGES, "reservationId", Charge::fromCsv, loadWarnings)) {
            Reservation res = findReservation(c.getReservationId());
            if (res == null) {
                loadWarnings.add("A charge for unknown reservation " + c.getReservationId() + " was skipped.");
            } else {
                charges.add(c);
                res.addCharge(c);
            }
        }

        int highestWaitlist = 0;
        for (WaitlistEntry e : fileManager.loadRecords(FileManager.WAITLIST, "id", WaitlistEntry::fromCsv, loadWarnings)) {
            waitlist.add(e);
            highestWaitlist = Math.max(highestWaitlist, Integer.parseInt(e.getId().substring(3)));
        }
        nextWaitlistNumber = highestWaitlist + 1;
        version++;
    }

    private static double readSetting(Properties props, String key, double fallback, double max) {
        try {
            double value = Double.parseDouble(props.getProperty(key, String.valueOf(fallback)));
            return value >= 0 && value <= max ? value : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Writes all files. Called after every change. */
    public synchronized void saveAll() throws ReservationException {
        version++;
        try {
            fileManager.saveRooms(rooms);
            fileManager.saveReservations(reservations);
            fileManager.saveRecords(FileManager.PAYMENTS, FileManager.PAYMENT_HEADER, payments);
            fileManager.saveRecords(FileManager.CHARGES, FileManager.CHARGE_HEADER, charges);
            fileManager.saveRecords(FileManager.USERS, FileManager.USER_HEADER, users);
            fileManager.saveRecords(FileManager.SEASONS, FileManager.SEASON_HEADER, seasons);
            fileManager.saveRecords(FileManager.WAITLIST, FileManager.WAITLIST_HEADER, waitlist);
        } catch (IOException e) {
            throw new ReservationException("Your change was made, but the data files could not be saved: "
                    + e.getMessage());
        }
    }

    private void saveQuietly() {
        try {
            saveAll();
        } catch (ReservationException e) {
            // used only for automatic background updates
        }
    }

    public synchronized boolean hasSavedData() {
        return fileManager.hasSavedData();
    }

    public synchronized List<String> getLoadWarnings() {
        return new ArrayList<>(loadWarnings);
    }

    public synchronized long getVersion() {
        return version;
    }

    public FileManager getFileManager() {
        return fileManager;
    }

    /** Adds a few example rooms (used on the very first run so the demo is not empty). */
    public synchronized void addSampleRooms() throws ReservationException {
        addRoomInternal(101, "Single", 1500, 1, 1, 2, "WiFi; TV; Aircon");
        addRoomInternal(102, "Single", 1500, 1, 1, 2, "WiFi; TV; Aircon");
        addRoomInternal(201, "Double", 2500, 2, 2, 4, "WiFi; TV; Aircon; Mini fridge");
        addRoomInternal(202, "Double", 2500, 2, 2, 4, "WiFi; TV; Aircon; Mini fridge");
        addRoomInternal(301, "Deluxe", 4500, 3, 2, 4, "WiFi; Smart TV; Aircon; Bathtub; City view");
        addRoomInternal(302, "Deluxe", 5000, 3, 2, 4, "WiFi; Smart TV; Aircon; Bathtub; Balcony");
        addRoomInternal(401, "Family", 6500, 4, 3, 6, "WiFi; Smart TV; Aircon; Sofa bed; Kitchenette");
        addRoomInternal(501, "Suite", 8000, 5, 2, 4, "WiFi; Smart TV; Aircon; Living area; Bathtub; City view");
        addRoomInternal(601, "Presidential Suite", 15000, 6, 3, 6,
                "WiFi; Smart TV; Aircon; Living area; Bathtub; Butler service; Panoramic view");
    }

    // =====================================================================
    //  LOGIN, ROLES AND USERS
    // =====================================================================

    /** Checks the username and password. On success this user becomes the "current user". */
    public synchronized User login(String username, String password) throws ReservationException {
        User user = findUser(username == null ? "" : username);
        if (user == null || !user.checkPassword(password)) {
            throw new ReservationException("Wrong username or password.");
        }
        currentUser = user;
        return user;
    }

    public synchronized void logout() {
        currentUser = null;
    }

    public synchronized User getCurrentUser() {
        return currentUser;
    }

    public synchronized boolean isAdmin() {
        return currentUser != null && currentUser.isAdmin();
    }

    private void requireAdmin() throws ReservationException {
        if (currentUser == null || !currentUser.isAdmin()) {
            throw new ReservationException("Only an Admin can do this. Please log in as an Admin.");
        }
    }

    private String actor() {
        return currentUser == null ? "system" : currentUser.getUsername();
    }

    private User findUser(String username) {
        for (User u : users) {
            if (u.getUsername().equalsIgnoreCase(username.trim())) {
                return u;
            }
        }
        return null;
    }

    public synchronized ArrayList<User> getUsers() {
        return new ArrayList<>(users);
    }

    public synchronized User addUser(String username, String password, String role) throws ReservationException {
        requireAdmin();
        User user;
        try {
            user = new User(username, password, role);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        if (findUser(user.getUsername()) != null) {
            throw new ReservationException("The username '" + user.getUsername() + "' is already taken.");
        }
        users.add(user);
        saveAll();
        return user;
    }

    /** An Admin can reset any password. Other users can change only their own. */
    public synchronized void changePassword(String username, String newPassword) throws ReservationException {
        User user = findUser(username);
        if (user == null) {
            throw new ReservationException("User '" + username + "' was not found.");
        }
        if (currentUser == null || (!currentUser.isAdmin() && currentUser != user)) {
            throw new ReservationException("You can only change your own password.");
        }
        try {
            user.setPassword(newPassword);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        saveAll();
    }

    public synchronized void deleteUser(String username) throws ReservationException {
        requireAdmin();
        User user = findUser(username);
        if (user == null) {
            throw new ReservationException("User '" + username + "' was not found.");
        }
        if (user == currentUser) {
            throw new ReservationException("You cannot delete the account you are logged in with.");
        }
        int adminCount = 0;
        for (User u : users) {
            if (u.isAdmin()) {
                adminCount++;
            }
        }
        if (user.isAdmin() && adminCount <= 1) {
            throw new ReservationException("You cannot delete the last Admin account.");
        }
        users.remove(user);
        saveAll();
    }

    // =====================================================================
    //  SETTINGS AND SEASONAL PRICING
    // =====================================================================

    public synchronized double getVatPercent() {
        return vatPercent;
    }

    public synchronized double getEarlyFeePercent() {
        return earlyFeePercent;
    }

    public synchronized double getLateFeePercent() {
        return lateFeePercent;
    }

    public synchronized void updateSettings(double vat, double earlyFee, double lateFee) throws ReservationException {
        requireAdmin();
        if (Double.isNaN(vat) || vat < 0 || vat > 100) {
            throw new ReservationException("VAT must be between 0 and 100 percent.");
        }
        if (Double.isNaN(earlyFee) || earlyFee < 0 || earlyFee > 100) {
            throw new ReservationException("The early check-out fee must be between 0 and 100 percent.");
        }
        if (Double.isNaN(lateFee) || lateFee < 0 || lateFee > 300) {
            throw new ReservationException("The late check-out fee must be between 0 and 300 percent.");
        }
        Properties props = new Properties();
        props.setProperty("vatPercent", String.valueOf(vat));
        props.setProperty("earlyFeePercent", String.valueOf(earlyFee));
        props.setProperty("lateFeePercent", String.valueOf(lateFee));
        try {
            fileManager.saveSettings(props);
        } catch (IOException e) {
            throw new ReservationException("Settings could not be saved: " + e.getMessage());
        }
        vatPercent = vat;
        earlyFeePercent = earlyFee;
        lateFeePercent = lateFee;
        version++;
    }

    public synchronized ArrayList<Season> getSeasons() {
        return new ArrayList<>(seasons);
    }

    public synchronized Season addSeason(String name, LocalDate start, LocalDate end, int percent)
            throws ReservationException {
        requireAdmin();
        Season season;
        try {
            season = new Season(name, start, end, percent);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        for (Season existing : seasons) {
            if (existing.overlaps(season)) {
                throw new ReservationException("These dates overlap the season '" + existing.getName() + "'.");
            }
        }
        seasons.add(season);
        saveAll();
        return season;
    }

    public synchronized void deleteSeason(int index) throws ReservationException {
        requireAdmin();
        if (index < 0 || index >= seasons.size()) {
            throw new ReservationException("Please select a season first.");
        }
        seasons.remove(index);
        saveAll();
    }

    /** 100 = normal price. A season can raise or lower it. */
    private int seasonPercentFor(LocalDate date) {
        for (Season season : seasons) {
            if (season.contains(date)) {
                return season.getPercent();
            }
        }
        return 100;
    }

    /** Adds up the price of every night, using seasonal prices. */
    private double computeRoomCharge(double rate, LocalDate in, LocalDate out) {
        double total = 0;
        for (LocalDate d = in; d.isBefore(out); d = d.plusDays(1)) {
            total += rate * seasonPercentFor(d) / 100.0;
        }
        return Math.round(total * 100.0) / 100.0;
    }

    // =====================================================================
    //  ROOM MANAGEMENT
    // =====================================================================

    public synchronized Room addRoom(int roomNumber, String roomType, double price) throws ReservationException {
        return addRoom(roomNumber, roomType, price, Math.max(0, roomNumber / 100),
                Room.defaultBeds(roomType), Room.defaultMaxGuests(roomType), "");
    }

    public synchronized Room addRoom(int roomNumber, String roomType, double price, int floor, int beds,
                                     int maxGuests, String amenities) throws ReservationException {
        requireAdmin();
        return addRoomInternal(roomNumber, roomType, price, floor, beds, maxGuests, amenities);
    }

    private Room addRoomInternal(int roomNumber, String roomType, double price, int floor, int beds,
                                 int maxGuests, String amenities) throws ReservationException {
        if (findRoom(roomNumber) != null) {
            throw new ReservationException("Room " + roomNumber + " already exists. Room numbers must be unique.");
        }
        Room room = createRoom(roomNumber, roomType, price, Room.HK_CLEAN, floor, beds, maxGuests, amenities, "");
        rooms.add(room);
        saveAll();
        return room;
    }

    /** Changes the room's details (not its housekeeping status or photo). */
    public synchronized Room updateRoomDetails(int roomNumber, String roomType, double price, int floor, int beds,
                                               int maxGuests, String amenities) throws ReservationException {
        requireAdmin();
        Room room = requireRoom(roomNumber);
        Room test = createRoom(roomNumber, roomType, price, room.getHousekeeping(), floor, beds, maxGuests,
                amenities, room.getPhoto()); // only to validate the new values
        room.setRoomType(test.getRoomType());
        room.setPricePerNight(test.getPricePerNight());
        room.setFloor(test.getFloor());
        room.setBedCount(test.getBedCount());
        room.setMaxGuests(test.getMaxGuests());
        room.setAmenities(test.getAmenities());
        saveAll();
        return room;
    }

    /**
     * Older, simpler update: type, price and "available" (false = out of service / under maintenance).
     */
    public synchronized Room updateRoom(int roomNumber, String roomType, double price, boolean available)
            throws ReservationException {
        requireAdmin();
        Room room = requireRoom(roomNumber);
        createRoom(roomNumber, roomType, price, Room.HK_CLEAN, room.getFloor(), room.getBedCount(),
                room.getMaxGuests(), room.getAmenities(), room.getPhoto()); // only to validate
        if (hasCheckedInGuest(roomNumber)) {
            throw new ReservationException("A guest is checked in to room " + roomNumber
                    + ". Check the guest out before changing the room's availability.");
        }
        room.setRoomType(roomType);
        room.setPricePerNight(price);
        if (!available) {
            room.setHousekeeping(Room.HK_MAINT);
        } else if (room.getHousekeeping().equals(Room.HK_MAINT)) {
            room.setHousekeeping(Room.HK_CLEAN);
        }
        saveAll();
        return room;
    }

    /** Housekeeping: Clean, Needs Cleaning or Under Maintenance. Receptionists may use this too. */
    public synchronized Room setHousekeeping(int roomNumber, String status) throws ReservationException {
        Room room = requireRoom(roomNumber);
        try {
            Room test = new Room(roomNumber, room.getRoomType(), room.getPricePerNight(), status,
                    room.getFloor(), room.getBedCount(), room.getMaxGuests(), "", "");
            if (test.getHousekeeping().equals(Room.HK_MAINT) && room.isOccupied()) {
                throw new ReservationException("A guest is checked in to room " + roomNumber
                        + ". Check the guest out before putting the room under maintenance.");
            }
            room.setHousekeeping(status);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        saveAll();
        return room;
    }

    /** Deletes a room that has never been booked. */
    public synchronized void deleteRoom(int roomNumber) throws ReservationException {
        requireAdmin();
        Room room = requireRoom(roomNumber);
        for (Reservation res : reservations) {
            if (res.getRoomNumber() == roomNumber) {
                throw new ReservationException("Room " + roomNumber + " has reservation records ("
                        + res.getReservationId() + "), so it cannot be deleted. "
                        + "Set it to 'Under Maintenance' instead to stop new bookings.");
            }
        }
        rooms.remove(room);
        saveAll();
    }

    /** Saves a picture for the room. The file must be a real PNG, JPG or GIF image. */
    public synchronized void setRoomPhoto(int roomNumber, File picture) throws ReservationException {
        requireAdmin();
        Room room = requireRoom(roomNumber);
        try {
            if (picture == null || !picture.isFile() || ImageIO.read(picture) == null) {
                throw new ReservationException("That file is not a valid picture (use PNG, JPG or GIF).");
            }
            room.setPhoto(fileManager.copyPhoto(picture, roomNumber));
        } catch (IOException e) {
            throw new ReservationException("The photo could not be saved: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        saveAll();
    }

    /** Turns IllegalArgumentException (from the Room setters) into our own ReservationException. */
    private Room createRoom(int number, String type, double price, String housekeeping, int floor, int beds,
                            int maxGuests, String amenities, String photo) throws ReservationException {
        try {
            return new Room(number, type, price, housekeeping, floor, beds, maxGuests, amenities, photo);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
    }

    public synchronized Room findRoom(int roomNumber) {
        for (Room room : rooms) {
            if (room.getRoomNumber() == roomNumber) {
                return room;
            }
        }
        return null;
    }

    private Room requireRoom(int roomNumber) throws ReservationException {
        Room room = findRoom(roomNumber);
        if (room == null) {
            throw new ReservationException("Room " + roomNumber + " was not found.");
        }
        return room;
    }

    /** Returns a COPY of the list so other classes cannot change our data by accident. */
    public synchronized ArrayList<Room> getAllRooms() {
        return new ArrayList<>(rooms);
    }

    /** SEARCH: by room number or room type (partial match, ignores upper/lower case). */
    public synchronized ArrayList<Room> searchRooms(String keyword) {
        String key = keyword == null ? "" : keyword.trim().toLowerCase();
        ArrayList<Room> result = new ArrayList<>();
        for (Room room : rooms) {
            boolean numberMatches = String.valueOf(room.getRoomNumber()).contains(key);
            boolean typeMatches = room.getRoomType().toLowerCase().contains(key);
            if (key.isEmpty() || numberMatches || typeMatches) {
                result.add(room);
            }
        }
        return result;
    }

    /** SORT: by room number or by price. */
    public synchronized ArrayList<Room> sortRooms(List<Room> list, String sortBy) {
        ArrayList<Room> sorted = new ArrayList<>(list);
        if ("Price (Low to High)".equals(sortBy)) {
            sorted.sort(Comparator.comparingDouble(Room::getPricePerNight)
                    .thenComparingInt(Room::getRoomNumber));
        } else if ("Price (High to Low)".equals(sortBy)) {
            sorted.sort(Comparator.comparingDouble(Room::getPricePerNight).reversed()
                    .thenComparingInt(Room::getRoomNumber));
        } else {
            sorted.sort(Comparator.comparingInt(Room::getRoomNumber));
        }
        return sorted;
    }

    // =====================================================================
    //  RESERVATIONS
    // =====================================================================

    /** Simple booking: one guest, no e-mail or ID. */
    public synchronized Reservation makeReservation(String guestName, String contactNumber, int roomNumber,
                                       LocalDate checkIn, LocalDate checkOut) throws ReservationException {
        return makeReservation(guestName, contactNumber, "", "", "", 1, roomNumber, checkIn, checkOut);
    }

    /** Booking at the front desk, with all guest details. */
    public synchronized Reservation makeReservation(String guestName, String contactNumber, String email,
                                       String idType, String idNumber, int numGuests, int roomNumber,
                                       LocalDate checkIn, LocalDate checkOut) throws ReservationException {
        Guest guest = createGuest(guestName, contactNumber, email, idType, idNumber); // validates first
        return createReservation(guest, roomNumber, checkIn, checkOut, numGuests, Reservation.SOURCE_DESK);
    }

    /** Booking made by a guest on the online booking website. */
    public synchronized Reservation makeOnlineReservation(String guestName, String contactNumber, String email,
                                             int numGuests, int roomNumber, LocalDate checkIn,
                                             LocalDate checkOut) throws ReservationException {
        Guest guest = createGuest(guestName, contactNumber, email, "", "");
        return createReservation(guest, roomNumber, checkIn, checkOut, numGuests, Reservation.SOURCE_ONLINE);
    }

    private Reservation createReservation(Guest guest, int roomNumber, LocalDate checkIn, LocalDate checkOut,
                                          int numGuests, String source) throws ReservationException {
        validateDates(checkIn, checkOut, LocalDate.now());
        Room room = findRoom(roomNumber);
        if (room == null) {
            throw new ReservationException("Room " + roomNumber + " does not exist.");
        }
        if (room.getHousekeeping().equals(Room.HK_MAINT)) {
            throw new ReservationException("Room " + roomNumber
                    + " is under maintenance and cannot be booked. Please choose another room.");
        }
        if (numGuests < 1 || numGuests > room.getMaxGuests()) {
            throw new ReservationException("Room " + roomNumber + " allows 1 to " + room.getMaxGuests()
                    + " guests. Please choose a bigger room or fewer guests.");
        }
        Reservation conflict = findConflict(roomNumber, checkIn, checkOut, null);
        if (conflict != null) {
            throw new ReservationException("Room " + roomNumber + " is already booked from "
                    + conflict.getCheckInDate() + " to " + conflict.getCheckOutDate()
                    + " (" + conflict.getReservationId() + "). Please choose other dates or another room.");
        }

        String id = String.format("RES-%04d", nextReservationNumber);
        Reservation reservation;
        try {
            reservation = new Reservation(id, guest, roomNumber, room.getPricePerNight(), checkIn, checkOut);
            reservation.setNumGuests(numGuests);
            reservation.setRoomCharge(computeRoomCharge(room.getPricePerNight(), checkIn, checkOut));
            reservation.setVatPercent(vatPercent);
            reservation.setSource(source);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        nextReservationNumber++;
        reservations.add(reservation);
        guests.putIfAbsent(guest.getKey(), guest);
        saveAll();
        notifyGuest(guest, "Booking confirmed " + id, "Hi " + guest.getName() + ", your reservation " + id
                + " is confirmed: Room " + roomNumber + ", " + checkIn + " to " + checkOut + " ("
                + reservation.getNights() + " night/s). Total: " + Room.formatMoney(reservation.getGrandTotal()) + ".");
        return reservation;
    }

    /** Shows the room charge BEFORE booking (used by the "Calculate Total" button). Seasonal prices included. */
    public synchronized double estimateTotal(int roomNumber, LocalDate checkIn, LocalDate checkOut)
            throws ReservationException {
        Room room = requireRoom(roomNumber);
        validateDates(checkIn, checkOut, null);
        return computeRoomCharge(room.getPricePerNight(), checkIn, checkOut);
    }

    /**
     * Changes or extends a booking.
     *  - Booked: room, dates and number of guests can change.
     *  - Checked-In: only the check-out date (extend or shorten) and number of guests can change.
     */
    public synchronized Reservation modifyReservation(String reservationId, int newRoomNumber, LocalDate newCheckIn,
                                         LocalDate newCheckOut, int newGuests) throws ReservationException {
        Reservation res = requireReservation(reservationId);
        boolean booked = res.getStatus().equals(Reservation.BOOKED);
        boolean checkedIn = res.getStatus().equals(Reservation.CHECKED_IN);
        if (!booked && !checkedIn) {
            throw new ReservationException("Only 'Booked' or 'Checked-In' reservations can be changed. "
                    + res.getReservationId() + " is " + res.getStatus() + ".");
        }
        if (checkedIn) {
            if (newRoomNumber != res.getRoomNumber()) {
                throw new ReservationException("The room cannot be changed after check-in.");
            }
            if (!newCheckIn.equals(res.getCheckInDate())) {
                throw new ReservationException("The check-in date cannot be changed after check-in.");
            }
            if (!newCheckOut.isAfter(LocalDate.now())) {
                throw new ReservationException("The new check-out date must be later than today.");
            }
        }
        validateDates(newCheckIn, newCheckOut, booked ? LocalDate.now() : null);
        Room room = requireRoom(newRoomNumber);
        if (room.getHousekeeping().equals(Room.HK_MAINT)) {
            throw new ReservationException("Room " + newRoomNumber + " is under maintenance.");
        }
        if (newGuests < 1 || newGuests > room.getMaxGuests()) {
            throw new ReservationException("Room " + newRoomNumber + " allows 1 to " + room.getMaxGuests() + " guests.");
        }
        Reservation conflict = findConflict(newRoomNumber, newCheckIn, newCheckOut, res.getReservationId());
        if (conflict != null) {
            throw new ReservationException("Room " + newRoomNumber + " is already booked from "
                    + conflict.getCheckInDate() + " to " + conflict.getCheckOutDate()
                    + " (" + conflict.getReservationId() + "). Please choose other dates or another room.");
        }
        double rate = newRoomNumber != res.getRoomNumber() ? room.getPricePerNight() : res.getRatePerNight();
        try {
            res.setRoomNumber(newRoomNumber);
            res.setRatePerNight(rate);
            res.setDates(newCheckIn, newCheckOut);
            res.setRoomCharge(computeRoomCharge(rate, newCheckIn, newCheckOut));
            res.setNumGuests(newGuests);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        saveAll();
        notifyGuest(res.getGuest(), "Booking changed " + res.getReservationId(), "Hi " + res.getGuest().getName()
                + ", your reservation " + res.getReservationId() + " was changed: Room " + res.getRoomNumber() + ", "
                + res.getCheckInDate() + " to " + res.getCheckOutDate() + ". New total: "
                + Room.formatMoney(res.getGrandTotal()) + ".");
        checkWaitlist(); // old dates may now be free for someone on the waitlist
        return res;
    }

    /** Cancels a reservation that has not been checked in yet. */
    public synchronized Reservation cancelReservation(String reservationId) throws ReservationException {
        Reservation res = requireReservation(reservationId);
        if (!res.getStatus().equals(Reservation.BOOKED)) {
            throw new ReservationException("Only reservations with status 'Booked' can be cancelled. "
                    + res.getReservationId() + " is " + res.getStatus() + ".");
        }
        res.setStatus(Reservation.CANCELLED);
        saveAll();
        notifyGuest(res.getGuest(), "Booking cancelled " + res.getReservationId(), "Hi " + res.getGuest().getName()
                + ", your reservation " + res.getReservationId() + " has been cancelled.");
        checkWaitlist();
        return res;
    }

    public synchronized Reservation checkIn(String reservationId) throws ReservationException {
        return checkIn(reservationId, LocalDate.now());
    }

    /** Check in a guest. The "today" parameter exists so the logic can be tested with any date. */
    public synchronized Reservation checkIn(String reservationId, LocalDate today) throws ReservationException {
        Reservation res = requireReservation(reservationId);
        if (!res.getStatus().equals(Reservation.BOOKED)) {
            throw new ReservationException("Cannot check in. " + res.getReservationId()
                    + " is already " + res.getStatus() + ".");
        }
        if (today.isBefore(res.getCheckInDate())) {
            throw new ReservationException("Too early to check in. The check-in date is "
                    + res.getCheckInDate() + ".");
        }
        if (!today.isBefore(res.getCheckOutDate())) {
            throw new ReservationException("This reservation has expired. The check-out date ("
                    + res.getCheckOutDate() + ") has already passed.");
        }
        Room room = findRoom(res.getRoomNumber());
        if (room == null) {
            throw new ReservationException("Room " + res.getRoomNumber() + " does not exist anymore.");
        }
        if (room.getHousekeeping().equals(Room.HK_MAINT)) {
            throw new ReservationException("Room " + res.getRoomNumber() + " is under maintenance. "
                    + "The guest cannot check in until it is fixed.");
        }
        if (room.isOccupied()) {
            throw new ReservationException("Room " + res.getRoomNumber()
                    + " is still occupied by another guest. Please check that guest out first.");
        }
        if (room.getHousekeeping().equals(Room.HK_DIRTY)) {
            throw new ReservationException("Room " + res.getRoomNumber()
                    + " still needs cleaning. Mark it 'Clean' in the Rooms section first.");
        }
        room.setOccupied(true);                 // room is now occupied
        res.setStatus(Reservation.CHECKED_IN);
        saveAll();
        return res;
    }

    /** A small helper object that remembers how a check-out will change the bill. */
    private static class CheckOutPlan {
        LocalDate newCheckOut;   // null = dates stay the same
        double newRoomCharge;
        double earlyFee;
        double lateFee;
        int lateDays;
        int earlyNights;
    }

    private CheckOutPlan planCheckOut(Reservation res, LocalDate today) {
        CheckOutPlan plan = new CheckOutPlan();
        if (today.isAfter(res.getCheckOutDate())) {
            plan.lateDays = (int) ChronoUnit.DAYS.between(res.getCheckOutDate(), today);
            plan.lateFee = Math.round(plan.lateDays * res.getRatePerNight() * lateFeePercent) / 100.0;
        } else if (today.isBefore(res.getCheckOutDate())) {
            int stayed = (int) Math.max(1, ChronoUnit.DAYS.between(res.getCheckInDate(), today));
            if (stayed < res.getNights()) {
                plan.newCheckOut = res.getCheckInDate().plusDays(stayed);
                plan.newRoomCharge = computeRoomCharge(res.getRatePerNight(), res.getCheckInDate(), plan.newCheckOut);
                plan.earlyNights = res.getNights() - stayed;
                plan.earlyFee = Math.round((res.calculateTotal() - plan.newRoomCharge) * earlyFeePercent) / 100.0;
            }
        }
        return plan;
    }

    /** Text that explains late / early check-out fees, for the confirmation window. Empty = no change. */
    public synchronized String previewCheckOut(String reservationId, LocalDate today) throws ReservationException {
        Reservation res = requireReservation(reservationId);
        if (!res.getStatus().equals(Reservation.CHECKED_IN)) {
            return "";
        }
        CheckOutPlan plan = planCheckOut(res, today);
        if (plan.lateFee > 0) {
            return "LATE check-out: " + plan.lateDays + " day/s after " + res.getCheckOutDate()
                    + ".\nLate fee: " + Room.formatMoney(plan.lateFee) + " (" + lateFeePercent + "% of the nightly rate per day).";
        }
        if (plan.newCheckOut != null) {
            return "EARLY check-out: " + plan.earlyNights + " night/s unused.\nThe room charge will be reduced to "
                    + Room.formatMoney(plan.newRoomCharge) + " and an early check-out fee of "
                    + Room.formatMoney(plan.earlyFee) + " (" + earlyFeePercent + "% of the unused nights) will be added.";
        }
        return "";
    }

    public synchronized Reservation checkOut(String reservationId) throws ReservationException {
        return checkOut(reservationId, LocalDate.now());
    }

    /**
     * Check out a guest. Late check-out adds a late fee; early check-out shortens the stay
     * and adds an early check-out fee. The room becomes available and "Needs Cleaning".
     */
    public synchronized Reservation checkOut(String reservationId, LocalDate today) throws ReservationException {
        Reservation res = requireReservation(reservationId);
        if (res.getStatus().equals(Reservation.BOOKED)) {
            throw new ReservationException("Cannot check out. The guest of " + res.getReservationId()
                    + " has not checked in yet.");
        }
        if (!res.getStatus().equals(Reservation.CHECKED_IN)) {
            throw new ReservationException("Cannot check out. " + res.getReservationId()
                    + " is already " + res.getStatus() + ".");
        }
        CheckOutPlan plan = planCheckOut(res, today);
        try {
            if (plan.newCheckOut != null) {
                res.setDates(res.getCheckInDate(), plan.newCheckOut);
                res.setRoomCharge(plan.newRoomCharge);
            }
            if (plan.lateFee > 0) {
                addChargeInternal(res, Charge.LATE_FEE, plan.lateDays + " day/s late", plan.lateFee);
            }
            if (plan.earlyFee > 0) {
                addChargeInternal(res, Charge.EARLY_FEE, plan.earlyNights + " unused night/s", plan.earlyFee);
            }
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        Room room = findRoom(res.getRoomNumber());
        if (room != null) {
            room.setOccupied(false);                   // room is free again
            room.setHousekeeping(Room.HK_DIRTY);       // and needs cleaning
        }
        res.setStatus(Reservation.CHECKED_OUT);
        saveAll();
        notifyGuest(res.getGuest(), "Thank you " + res.getReservationId(), "Hi " + res.getGuest().getName()
                + ", thank you for staying with us! Your total bill is " + Room.formatMoney(res.getGrandTotal())
                + (res.getBalance() > 0 ? " (balance due " + Room.formatMoney(res.getBalance()) + ")." : "."));
        return res;
    }

    // ---------- finding, searching and sorting reservations ----------

    public synchronized Reservation findReservation(String reservationId) {
        if (reservationId == null) {
            return null;
        }
        for (Reservation res : reservations) {
            if (res.getReservationId().equalsIgnoreCase(reservationId.trim())) {
                return res;
            }
        }
        return null;
    }

    public synchronized ArrayList<Reservation> getAllReservations() {
        return new ArrayList<>(reservations);
    }

    /** The booking (not cancelled) that uses this room on the night of this date, or null. */
    public synchronized Reservation findReservationOnNight(int roomNumber, LocalDate date) {
        for (Reservation res : reservations) {
            if (res.getRoomNumber() == roomNumber && !res.getStatus().equals(Reservation.CANCELLED)
                    && res.coversNight(date)) {
                return res;
            }
        }
        return null;
    }

    /** SEARCH: by reservation ID or guest name (partial match, ignores upper/lower case). */
    public synchronized ArrayList<Reservation> searchReservations(String keyword) {
        String key = keyword == null ? "" : keyword.trim().toLowerCase();
        ArrayList<Reservation> result = new ArrayList<>();
        for (Reservation res : reservations) {
            boolean idMatches = res.getReservationId().toLowerCase().contains(key);
            boolean nameMatches = res.getGuest().getName().toLowerCase().contains(key);
            if (key.isEmpty() || idMatches || nameMatches) {
                result.add(res);
            }
        }
        return result;
    }

    /** SORT: by ID, check-in date, guest name or room number. */
    public synchronized ArrayList<Reservation> sortReservations(List<Reservation> list, String sortBy) {
        ArrayList<Reservation> sorted = new ArrayList<>(list);
        if ("Check-in Date".equals(sortBy)) {
            sorted.sort(Comparator.comparing(Reservation::getCheckInDate)
                    .thenComparing(Reservation::getReservationId));
        } else if ("Guest Name".equals(sortBy)) {
            sorted.sort(Comparator.comparing((Reservation r) -> r.getGuest().getName().toLowerCase())
                    .thenComparing(Reservation::getReservationId));
        } else if ("Room Number".equals(sortBy)) {
            sorted.sort(Comparator.comparingInt(Reservation::getRoomNumber)
                    .thenComparing(Reservation::getReservationId));
        } else {
            sorted.sort(Comparator.comparing(Reservation::getReservationId));
        }
        return sorted;
    }

    /** Rooms that can be booked for these dates and this many guests (used by the online booking page). */
    public synchronized ArrayList<Room> getAvailableRooms(LocalDate checkIn, LocalDate checkOut, int numGuests)
            throws ReservationException {
        validateDates(checkIn, checkOut, LocalDate.now());
        ArrayList<Room> result = new ArrayList<>();
        for (Room room : sortRooms(rooms, "Room Number")) {
            if (!room.getHousekeeping().equals(Room.HK_MAINT) && numGuests <= room.getMaxGuests()
                    && findConflict(room.getRoomNumber(), checkIn, checkOut, null) == null) {
                result.add(room);
            }
        }
        return result;
    }

    // =====================================================================
    //  BILLING: CHARGES, PAYMENTS, DISCOUNTS
    // =====================================================================

    public synchronized String getReceipt(String reservationId) throws ReservationException {
        return requireReservation(reservationId).generateReceipt();
    }

    /** Adds food, laundry, minibar or other charges. Only for guests who are checked in. */
    public synchronized Charge addCharge(String reservationId, String category, String description, double amount)
            throws ReservationException {
        Reservation res = requireReservation(reservationId);
        if (!res.getStatus().equals(Reservation.CHECKED_IN)) {
            throw new ReservationException("Extra charges can only be added to guests who are checked in. "
                    + res.getReservationId() + " is " + res.getStatus() + ".");
        }
        Charge charge;
        try {
            charge = addChargeInternal(res, category, description, amount);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        saveAll();
        return charge;
    }

    private Charge addChargeInternal(Reservation res, String category, String description, double amount) {
        Charge charge = new Charge(res.getReservationId(), category, description, amount, LocalDateTime.now(), actor());
        charges.add(charge);
        res.addCharge(charge);
        return charge;
    }

    /** Admin only: removes (waives) one charge. The index is the position in the reservation's charge list. */
    public synchronized void removeCharge(String reservationId, int index) throws ReservationException {
        requireAdmin();
        Reservation res = requireReservation(reservationId);
        ArrayList<Charge> list = res.getCharges();
        if (index < 0 || index >= list.size()) {
            throw new ReservationException("Please choose a charge to remove.");
        }
        Charge charge = list.get(index);
        res.removeCharge(charge);
        charges.remove(charge);
        saveAll();
    }

    public synchronized Payment addPayment(String reservationId, String type, double amount, String method,
                                           String note) throws ReservationException {
        return addPayment(reservationId, type, amount, method, note, LocalDateTime.now());
    }

    /**
     * Records a deposit, a payment or a refund (the "when" parameter lets tests use any date).
     *  - Deposit / Payment cannot be more than the balance.
     *  - Refund is Admin only and cannot be more than the money already paid.
     */
    public synchronized Payment addPayment(String reservationId, String type, double amount, String method,
                                           String note, LocalDateTime when) throws ReservationException {
        Reservation res = requireReservation(reservationId);
        Payment payment;
        try {
            payment = new Payment(reservationId, type, amount, method, when, actor(), note);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        if (payment.isRefund()) {
            requireAdmin();
            if (payment.getAmount() > res.getPaidTotal() + 0.005) {
                throw new ReservationException("A refund cannot be more than the money already paid ("
                        + Room.formatMoney(res.getPaidTotal()) + ").");
            }
        } else {
            if (res.getStatus().equals(Reservation.CANCELLED)) {
                throw new ReservationException("This reservation is cancelled. Only a refund can be recorded.");
            }
            if (res.getBalance() <= 0.005) {
                throw new ReservationException("This reservation has no balance to pay.");
            }
            if (payment.getAmount() > res.getBalance() + 0.005) {
                throw new ReservationException("The amount is more than the balance of "
                        + Room.formatMoney(res.getBalance()) + ".");
            }
        }
        payments.add(payment);
        res.addPayment(payment);
        saveAll();
        return payment;
    }

    /** Admin only: gives the guest a discount (0 to 100 percent) on this bill. */
    public synchronized Reservation setDiscount(String reservationId, double percent) throws ReservationException {
        requireAdmin();
        Reservation res = requireReservation(reservationId);
        if (res.getStatus().equals(Reservation.CANCELLED)) {
            throw new ReservationException("A cancelled reservation cannot get a discount.");
        }
        try {
            res.setDiscountPercent(percent);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        saveAll();
        return res;
    }

    public synchronized ArrayList<Payment> getAllPayments() {
        return new ArrayList<>(payments);
    }

    // =====================================================================
    //  GUESTS
    // =====================================================================

    /** A small summary of one guest, used by the Guests screen. */
    public static class GuestSummary {
        public final Guest guest;
        public final int visits;
        public final LocalDate lastStay;
        public final double totalBilled;

        GuestSummary(Guest guest, int visits, LocalDate lastStay, double totalBilled) {
            this.guest = guest;
            this.visits = visits;
            this.lastStay = lastStay;
            this.totalBilled = totalBilled;
        }
    }

    /** All guests (optionally filtered by name, contact number or ID number) with their history totals. */
    public synchronized ArrayList<GuestSummary> getGuestSummaries(String keyword) {
        String key = keyword == null ? "" : keyword.trim().toLowerCase();
        ArrayList<GuestSummary> result = new ArrayList<>();
        for (Guest guest : guests.values()) {
            boolean matches = key.isEmpty() || guest.getName().toLowerCase().contains(key)
                    || guest.getContactNumber().contains(key) || guest.getIdNumber().toLowerCase().contains(key);
            if (!matches) {
                continue;
            }
            int visits = 0;
            LocalDate last = null;
            double total = 0;
            for (Reservation res : getReservationsForGuest(guest)) {
                if (!res.getStatus().equals(Reservation.CANCELLED)) {
                    visits++;
                    if (last == null || res.getCheckInDate().isAfter(last)) {
                        last = res.getCheckInDate();
                    }
                    if (res.getStatus().equals(Reservation.CHECKED_OUT)) {
                        total += res.getGrandTotal();
                    }
                }
            }
            result.add(new GuestSummary(guest, visits, last, Math.round(total * 100.0) / 100.0));
        }
        result.sort(Comparator.comparing((GuestSummary s) -> s.guest.getName().toLowerCase()));
        return result;
    }

    public synchronized ArrayList<Reservation> getReservationsForGuest(Guest guest) {
        ArrayList<Reservation> result = new ArrayList<>();
        for (Reservation res : reservations) {
            if (res.getGuest().getKey().equals(guest.getKey())) {
                result.add(res);
            }
        }
        result.sort(Comparator.comparing(Reservation::getCheckInDate).reversed());
        return result;
    }

    /** Saves the e-mail and ID details of a guest (the guest is found by name and contact number). */
    public synchronized void updateGuestDetails(String name, String contact, String email, String idType,
                                                String idNumber) throws ReservationException {
        Guest guest = null;
        for (Guest g : guests.values()) {
            if (g.getName().equalsIgnoreCase(name == null ? "" : name.trim())
                    && g.getContactNumber().equals(contact == null ? "" : contact.trim())) {
                guest = g;
            }
        }
        if (guest == null) {
            throw new ReservationException("Guest was not found.");
        }
        try {
            new Guest(guest.getName(), guest.getContactNumber(), email, idType, idNumber); // validate first
            guest.setEmail(email);
            guest.setIdDetails(idType, idNumber);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        saveAll();
    }

    // =====================================================================
    //  WAITLIST
    // =====================================================================

    public synchronized WaitlistEntry addToWaitlist(String name, String contact, String email, String roomType,
                                                    LocalDate checkIn, LocalDate checkOut, int numGuests)
            throws ReservationException {
        Guest guest = createGuest(name, contact, email, "", "");
        validateDates(checkIn, checkOut, LocalDate.now());
        WaitlistEntry entry;
        try {
            entry = new WaitlistEntry(String.format("WL-%04d", nextWaitlistNumber), guest, roomType, checkIn,
                    checkOut, numGuests, WaitlistEntry.WAITING, LocalDate.now());
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        nextWaitlistNumber++;
        waitlist.add(entry);
        saveAll();
        return entry;
    }

    public synchronized ArrayList<WaitlistEntry> getWaitlist() {
        return new ArrayList<>(waitlist);
    }

    public synchronized int getWaitingCount() {
        int count = 0;
        for (WaitlistEntry e : waitlist) {
            if (e.isOpen()) {
                count++;
            }
        }
        return count;
    }

    public synchronized WaitlistEntry removeFromWaitlist(String id) throws ReservationException {
        WaitlistEntry entry = requireWaitlist(id);
        if (!entry.isOpen()) {
            throw new ReservationException(id + " is already " + entry.getStatus() + ".");
        }
        entry.setStatus(WaitlistEntry.REMOVED);
        saveAll();
        return entry;
    }

    /** First room that matches the wanted type and dates, or null if everything is full. */
    public synchronized Room findAvailableRoom(String roomType, LocalDate checkIn, LocalDate checkOut, int numGuests) {
        for (Room room : sortRooms(rooms, "Room Number")) {
            boolean typeOk = WaitlistEntry.ANY_TYPE.equalsIgnoreCase(roomType) || room.getRoomType().equalsIgnoreCase(roomType);
            if (typeOk && !room.getHousekeeping().equals(Room.HK_MAINT) && numGuests <= room.getMaxGuests()
                    && findConflict(room.getRoomNumber(), checkIn, checkOut, null) == null) {
                return room;
            }
        }
        return null;
    }

    /** Looks at everyone who is waiting. If a room is now free for them, they are notified. Returns how many. */
    public synchronized int checkWaitlist() {
        int count = 0;
        for (WaitlistEntry e : waitlist) {
            if (e.getStatus().equals(WaitlistEntry.WAITING) && !e.getCheckIn().isBefore(LocalDate.now())
                    && findAvailableRoom(e.getRoomType(), e.getCheckIn(), e.getCheckOut(), e.getNumGuests()) != null) {
                e.setStatus(WaitlistEntry.NOTIFIED);
                notifyGuest(e.getGuest(), "A room is available " + e.getId(), "Hi " + e.getGuest().getName()
                        + ", good news! A room is now available for " + e.getCheckIn() + " to " + e.getCheckOut()
                        + ". Please contact the hotel to confirm your booking.");
                count++;
            }
        }
        if (count > 0) {
            saveQuietly();
        }
        return count;
    }

    /** Turns a waitlist entry into a real reservation, if a room is available. */
    public synchronized Reservation bookFromWaitlist(String id) throws ReservationException {
        WaitlistEntry entry = requireWaitlist(id);
        if (!entry.isOpen()) {
            throw new ReservationException(id + " is already " + entry.getStatus() + ".");
        }
        Room room = findAvailableRoom(entry.getRoomType(), entry.getCheckIn(), entry.getCheckOut(), entry.getNumGuests());
        if (room == null) {
            throw new ReservationException("There is still no room available for these dates and guests.");
        }
        Reservation res = createReservation(entry.getGuest(), room.getRoomNumber(), entry.getCheckIn(),
                entry.getCheckOut(), entry.getNumGuests(), Reservation.SOURCE_DESK);
        entry.setStatus(WaitlistEntry.BOOKED);
        saveAll();
        return res;
    }

    private WaitlistEntry requireWaitlist(String id) throws ReservationException {
        for (WaitlistEntry e : waitlist) {
            if (e.getId().equalsIgnoreCase(id == null ? "" : id.trim())) {
                return e;
            }
        }
        throw new ReservationException("Waitlist entry '" + id + "' was not found.");
    }

    // =====================================================================
    //  DASHBOARD NUMBERS
    // =====================================================================

    public synchronized int getTotalRooms() {
        return rooms.size();
    }

    public synchronized int getAvailableRoomCount() {
        int count = 0;
        for (Room room : rooms) {
            if (room.isAvailable()) {
                count++;
            }
        }
        return count;
    }

    public synchronized int getRoomsNeedingCleaning() {
        int count = 0;
        for (Room room : rooms) {
            if (room.getHousekeeping().equals(Room.HK_DIRTY)) {
                count++;
            }
        }
        return count;
    }

    public synchronized int getTotalReservations() {
        return reservations.size();
    }

    public synchronized int countByStatus(String status) {
        int count = 0;
        for (Reservation res : reservations) {
            if (res.getStatus().equals(status)) {
                count++;
            }
        }
        return count;
    }

    public synchronized int getArrivalsToday() {
        int count = 0;
        for (Reservation res : reservations) {
            if (res.getStatus().equals(Reservation.BOOKED) && res.getCheckInDate().equals(LocalDate.now())) {
                count++;
            }
        }
        return count;
    }

    public synchronized int getDeparturesToday() {
        int count = 0;
        for (Reservation res : reservations) {
            if (res.getStatus().equals(Reservation.CHECKED_IN) && !res.getCheckOutDate().isAfter(LocalDate.now())) {
                count++;
            }
        }
        return count;
    }

    /** How many rooms are used (not cancelled bookings) on the night of this date. Used by reports. */
    public synchronized int getOccupiedRoomCount(LocalDate date) {
        int count = 0;
        for (Reservation res : reservations) {
            if (!res.getStatus().equals(Reservation.CANCELLED) && res.coversNight(date)) {
                count++;
            }
        }
        return count;
    }

    // =====================================================================
    //  PRIVATE HELPERS
    // =====================================================================

    private Reservation requireReservation(String reservationId) throws ReservationException {
        Reservation res = findReservation(reservationId);
        if (res == null) {
            throw new ReservationException("Reservation '" + (reservationId == null ? "" : reservationId.trim())
                    + "' was not found.");
        }
        return res;
    }

    /** Date rules. If "today" is not null, the check-in date may not be in the past. */
    private void validateDates(LocalDate checkIn, LocalDate checkOut, LocalDate today)
            throws ReservationException {
        if (checkIn == null || checkOut == null) {
            throw new ReservationException("Check-in and check-out dates are required.");
        }
        if (today != null && checkIn.isBefore(today)) {
            throw new ReservationException("The check-in date cannot be in the past.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new ReservationException("The check-out date must be later than the check-in date.");
        }
        if (checkIn.plusDays(Reservation.MAX_NIGHTS).isBefore(checkOut)) {
            throw new ReservationException("A stay cannot be longer than " + Reservation.MAX_NIGHTS + " nights.");
        }
    }

    /** Finds an ACTIVE reservation of the same room whose dates overlap. Returns null if none. */
    private Reservation findConflict(int roomNumber, LocalDate checkIn, LocalDate checkOut, String ignoreId) {
        for (Reservation res : reservations) {
            boolean sameRoom = res.getRoomNumber() == roomNumber;
            boolean isIgnored = ignoreId != null && res.getReservationId().equals(ignoreId);
            if (sameRoom && res.isActive() && !isIgnored && res.overlaps(checkIn, checkOut)) {
                return res;
            }
        }
        return null;
    }

    private boolean hasCheckedInGuest(int roomNumber) {
        for (Reservation res : reservations) {
            if (res.getRoomNumber() == roomNumber && res.getStatus().equals(Reservation.CHECKED_IN)) {
                return true;
            }
        }
        return false;
    }

    /** Validates the guest data. A returning guest (same name and contact) is reused and updated. */
    private Guest createGuest(String name, String contact, String email, String idType, String idNumber)
            throws ReservationException {
        Guest newGuest;
        try {
            newGuest = new Guest(name, contact, email, idType, idNumber);
        } catch (IllegalArgumentException e) {
            throw new ReservationException(e.getMessage());
        }
        Guest existing = guests.get(newGuest.getKey());
        if (existing == null) {
            return newGuest;
        }
        if (!newGuest.getEmail().isEmpty()) {
            existing.setEmail(newGuest.getEmail());
        }
        if (newGuest.hasIdDetails()) {
            existing.setIdDetails(newGuest.getIdType(), newGuest.getIdNumber());
        }
        return existing; // reuse a returning guest
    }

    /** While loading: makes all reservations of the same guest share ONE Guest object. */
    private Guest canonicalGuest(Guest guest) {
        Guest existing = guests.get(guest.getKey());
        if (existing == null) {
            guests.put(guest.getKey(), guest);
            return guest;
        }
        if (existing.getEmail().isEmpty() && !guest.getEmail().isEmpty()) {
            existing.setEmail(guest.getEmail());
        }
        if (!existing.hasIdDetails() && guest.hasIdDetails()) {
            existing.setIdDetails(guest.getIdType(), guest.getIdNumber());
        }
        return existing;
    }

    /** Sends an SMS (always) and an e-mail (if the guest gave one) through the Notifier. */
    private void notifyGuest(Guest guest, String subject, String body) {
        notifier.send("SMS", guest.getContactNumber(), subject, body);
        if (!guest.getEmail().isEmpty()) {
            notifier.send("EMAIL", guest.getEmail(), subject, body);
        }
    }

    /** "RES-0007" -> 7 */
    private int numberFromId(String reservationId) {
        return Integer.parseInt(reservationId.substring(4));
    }
}
