package hotel;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.Function;

/**
 * FILE HANDLING: saves and loads all application data using text files in the "data" folder.
 *
 *   rooms.csv, reservations.csv, payments.csv, charges.csv, users.csv, seasons.csv, waitlist.csv
 *   settings.properties   (VAT and check-out fee settings)
 *   outbox.log            (the SMS / e-mail messages)
 *   photos/               (room photos)
 *
 * SAFETY:
 *  - A missing file is NOT an error (the app just starts empty).
 *  - A bad line is skipped and reported as a warning; the program keeps running.
 *  - If a file had problems, a copy is saved as ".bak" so nothing is lost.
 *  - Saving writes to a temporary file first, then replaces the real file.
 */
public class FileManager {

    public static final String ROOMS = "rooms.csv";
    public static final String RESERVATIONS = "reservations.csv";
    public static final String PAYMENTS = "payments.csv";
    public static final String CHARGES = "charges.csv";
    public static final String USERS = "users.csv";
    public static final String SEASONS = "seasons.csv";
    public static final String WAITLIST = "waitlist.csv";
    private static final String SETTINGS = "settings.properties";

    public static final String ROOM_HEADER =
            "roomNumber,roomType,pricePerNight,housekeeping,floor,beds,maxGuests,amenities,photo";
    public static final String RESERVATION_HEADER = "reservationId,guestName,contactNumber,roomNumber,ratePerNight,"
            + "checkIn,checkOut,status,numGuests,roomCharge,discountPercent,vatPercent,source,email,idType,idNumber";
    public static final String PAYMENT_HEADER = "reservationId,type,amount,method,dateTime,recordedBy,note";
    public static final String CHARGE_HEADER = "reservationId,category,description,amount,dateTime,recordedBy";
    public static final String USER_HEADER = "username,role,salt,passwordHash";
    public static final String SEASON_HEADER = "name,startDate,endDate,percent";
    public static final String WAITLIST_HEADER =
            "id,guestName,contactNumber,email,roomType,checkIn,checkOut,numGuests,status,createdOn";

    private static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;

    private final File dataFolder;

    public FileManager(String folderPath) {
        this.dataFolder = new File(folderPath);
    }

    public File getDataFolder() {
        return dataFolder;
    }

    /** True if the program has been run before and saved something. */
    public boolean hasSavedData() {
        return new File(dataFolder, ROOMS).exists() || new File(dataFolder, RESERVATIONS).exists()
                || new File(dataFolder, USERS).exists();
    }

    // ================= SAVING =================

    public void saveRooms(List<Room> rooms) throws IOException {
        saveRecords(ROOMS, ROOM_HEADER, rooms);
    }

    public void saveReservations(List<Reservation> reservations) throws IOException {
        saveRecords(RESERVATIONS, RESERVATION_HEADER, reservations);
    }

    /**
     * POLYMORPHISM: "? extends CsvRecord" means "a list of anything that is a CsvRecord".
     * The loop calls toCsv() and Java automatically runs the version of the real class
     * (Room, Reservation, Payment, User ...).
     */
    public void saveRecords(String fileName, String header, List<? extends CsvRecord> records) throws IOException {
        ensureFolder();
        File file = new File(dataFolder, fileName);
        File tempFile = new File(file.getPath() + ".tmp");
        try (BufferedWriter writer = Files.newBufferedWriter(tempFile.toPath(), StandardCharsets.UTF_8)) {
            writer.write(header);
            writer.newLine();
            for (CsvRecord record : records) {
                writer.write(record.toCsv());
                writer.newLine();
            }
        }
        Files.move(tempFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private void ensureFolder() throws IOException {
        if (!dataFolder.exists() && !dataFolder.mkdirs()) {
            throw new IOException("Could not create the data folder: " + dataFolder.getPath());
        }
    }

    // ================= LOADING =================

    public ArrayList<Room> loadRooms(List<String> warnings) {
        return loadRecords(ROOMS, "roomNumber", Room::fromCsv, warnings);
    }

    public ArrayList<Reservation> loadReservations(List<String> warnings) {
        return loadRecords(RESERVATIONS, "reservationId", Reservation::fromCsv, warnings);
    }

    /**
     * Loads every valid line of a CSV file. The "parser" turns one line into an object
     * (for example Room::fromCsv). Problems are added to the warnings list (never thrown).
     */
    public <T> ArrayList<T> loadRecords(String fileName, String headerStart, Function<String, T> parser,
                                        List<String> warnings) {
        ArrayList<T> result = new ArrayList<>();
        File file = new File(dataFolder, fileName);
        List<String> lines = readLines(file, warnings);
        boolean hadProblem = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.isEmpty() || (i == 0 && line.startsWith(headerStart))) {
                continue; // skip blank lines and the header
            }
            try {
                result.add(parser.apply(line));
            } catch (RuntimeException e) {
                warnings.add(fileName + " line " + (i + 1) + " was skipped: " + e.getMessage());
                hadProblem = true;
            }
        }
        if (hadProblem) {
            backup(file);
        }
        return result;
    }

    /** Reads every line of a file. A missing or unreadable file gives an empty list. */
    private List<String> readLines(File file, List<String> warnings) {
        if (!file.exists()) {
            return new ArrayList<>(); // first run: nothing to load
        }
        try {
            return Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            warnings.add(file.getName() + " could not be read (" + e.getClass().getSimpleName()
                    + "). It was ignored.");
            backup(file);
            return new ArrayList<>();
        }
    }

    /** Copies a problem file to "<name>.bak" so the original data is never lost. */
    private void backup(File file) {
        try {
            Files.copy(file.toPath(), new File(file.getPath() + ".bak").toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // A failed backup should never crash the program, so we just ignore it.
        }
    }

    // ================= SETTINGS =================

    public Properties loadSettings() {
        Properties props = new Properties();
        File file = new File(dataFolder, SETTINGS);
        if (file.exists()) {
            try (InputStream in = Files.newInputStream(file.toPath())) {
                props.load(in);
            } catch (IOException | IllegalArgumentException e) {
                // use the defaults
            }
        }
        return props;
    }

    public void saveSettings(Properties props) throws IOException {
        ensureFolder();
        try (OutputStream out = Files.newOutputStream(new File(dataFolder, SETTINGS).toPath())) {
            props.store(out, "Hotel Reservation System settings");
        }
    }

    /** Loads any small .properties file from the data folder (empty if missing or unreadable). */
    public Properties loadProps(String fileName) {
        Properties props = new Properties();
        File file = new File(dataFolder, fileName);
        if (file.exists()) {
            try (InputStream in = Files.newInputStream(file.toPath())) {
                props.load(in);
            } catch (IOException | IllegalArgumentException e) {
                // use the defaults
            }
        }
        return props;
    }

    public void saveProps(String fileName, Properties props, String comment) throws IOException {
        ensureFolder();
        try (OutputStream out = Files.newOutputStream(new File(dataFolder, fileName).toPath())) {
            props.store(out, comment);
        }
    }

    // ================= LOG FILE (outbox) =================

    /** Adds one line to a text file. A problem here never crashes the program. */
    public void appendLine(String fileName, String line) {
        try {
            ensureFolder();
            Files.write(new File(dataFolder, fileName).toPath(), (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // ignore: failing to write a log must not stop a booking
        }
    }

    public String readText(String fileName) {
        File file = new File(dataFolder, fileName);
        if (!file.exists()) {
            return "";
        }
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    // ================= ROOM PHOTOS =================

    /** Copies a picture into data/photos and returns the stored file name (example: room-101.png). */
    public String copyPhoto(File source, int roomNumber) throws IOException {
        String name = source.getName().toLowerCase();
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : "";
        if (!ext.equals("png") && !ext.equals("jpg") && !ext.equals("jpeg") && !ext.equals("gif")) {
            throw new IOException("Photo must be a PNG, JPG or GIF file.");
        }
        if (!source.isFile() || source.length() > MAX_PHOTO_BYTES) {
            throw new IOException("Photo must be a file of 5 MB or less.");
        }
        File folder = new File(dataFolder, "photos");
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IOException("Could not create the photos folder.");
        }
        String stored = "room-" + roomNumber + "." + ext;
        Files.copy(source.toPath(), new File(folder, stored).toPath(), StandardCopyOption.REPLACE_EXISTING);
        return stored;
    }

    /** Returns the photo file, or null when the name is empty, unsafe or the file is missing. */
    public File getPhotoFile(String photoName) {
        if (photoName == null || !photoName.matches("[A-Za-z0-9._-]{1,100}") || photoName.contains("..")) {
            return null;
        }
        File file = new File(new File(dataFolder, "photos"), photoName);
        return file.isFile() ? file : null;
    }
}
