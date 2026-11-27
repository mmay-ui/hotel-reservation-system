package hotel;

/**
 * INHERITANCE: Guest "is a" Person.
 * It gets name, contactNumber and all the validation from Person for free,
 * and adds an optional e-mail address and ID details.
 *
 * POLYMORPHISM: Guest OVERRIDES getRole() from Person.
 */
public class Guest extends Person {

    /** The first (empty) choice means "no ID given yet". */
    public static final String[] ID_TYPES =
            {"", "Passport", "Driver's License", "National ID", "UMID", "Other"};

    private String email = "";
    private String idType = "";
    private String idNumber = "";

    public Guest(String name, String contactNumber) {
        super(name, contactNumber); // call the Person constructor
    }

    public Guest(String name, String contactNumber, String email, String idType, String idNumber) {
        super(name, contactNumber);
        setEmail(email);
        setIdDetails(idType, idNumber);
    }

    @Override
    public String getRole() {
        return "Guest";
    }

    public String getEmail() {
        return email;
    }

    /** E-mail is optional. If given, it must look like name@site.com (no commas or spaces). */
    public final void setEmail(String email) {
        String cleaned = email == null ? "" : email.trim();
        if (!cleaned.isEmpty() && !cleaned.matches("[^@\\s,]+@[^@\\s,]+\\.[^@\\s,]+")) {
            throw new IllegalArgumentException("E-mail address is not valid (example: juan@email.com).");
        }
        this.email = cleaned;
    }

    public String getIdType() {
        return idType;
    }

    public String getIdNumber() {
        return idNumber;
    }

    public boolean hasIdDetails() {
        return !idType.isEmpty() && !idNumber.isEmpty();
    }

    /** ID details are optional, but type and number must come together. */
    public final void setIdDetails(String type, String number) {
        String cleanType = type == null ? "" : type.trim();
        String cleanNumber = number == null ? "" : number.trim();
        if (cleanType.isEmpty()) {
            if (!cleanNumber.isEmpty()) {
                throw new IllegalArgumentException("Please choose an ID type for the ID number.");
            }
            this.idType = "";
            this.idNumber = "";
            return;
        }
        String matched = null;
        for (String allowed : ID_TYPES) {
            if (!allowed.isEmpty() && allowed.equalsIgnoreCase(cleanType)) {
                matched = allowed;
            }
        }
        if (matched == null) {
            throw new IllegalArgumentException("ID type is not valid.");
        }
        if (!cleanNumber.matches("[A-Za-z0-9-]{4,30}")) {
            throw new IllegalArgumentException(
                    "ID number must be 4 to 30 characters (letters, numbers and dashes only).");
        }
        this.idType = matched;
        this.idNumber = cleanNumber;
    }

    /** Two bookings belong to the same guest when name and contact number are the same. */
    public String getKey() {
        return getName().toLowerCase() + "|" + getContactNumber();
    }
}
