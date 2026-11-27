package hotel;

/**
 * ABSTRACT PARENT CLASS (Abstraction + Inheritance)
 *
 * Stores the information every person has: a name and a contact number.
 * You cannot write "new Person(...)" because the class is abstract.
 * Child classes (like Guest) must implement getRole().
 *
 * ENCAPSULATION: the fields are private. They can only be changed through
 * the setters, and the setters VALIDATE the data first.
 */
public abstract class Person {

    private String name;
    private String contactNumber;

    public Person(String name, String contactNumber) {
        setName(name);
        setContactNumber(contactNumber);
    }

    public String getName() {
        return name;
    }

    /** Validates the name: not empty, at least 2 characters, letters only. */
    public void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Name cannot be empty.");
        }
        String cleaned = name.trim().replaceAll("\\s+", " ");
        if (cleaned.length() < 2) {
            throw new IllegalArgumentException("Name must have at least 2 characters.");
        }
        // Letters, spaces, dot, apostrophe and hyphen only (no commas, so CSV stays safe)
        if (!cleaned.matches("[\\p{L} .'-]+")) {
            throw new IllegalArgumentException(
                    "Name may only contain letters, spaces, dots, apostrophes and hyphens.");
        }
        this.name = cleaned;
    }

    public String getContactNumber() {
        return contactNumber;
    }

    /** Validates the contact number: 7 to 15 digits, optional leading "+". */
    public void setContactNumber(String contactNumber) {
        if (contactNumber == null || contactNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Contact number cannot be empty.");
        }
        String cleaned = contactNumber.trim().replaceAll("[\\s-]", "");
        if (!cleaned.matches("\\+?[0-9]{7,15}")) {
            throw new IllegalArgumentException(
                    "Contact number must contain 7 to 15 digits (a leading + is allowed).");
        }
        this.contactNumber = cleaned;
    }

    /** ABSTRACT METHOD: every child class must provide its own role. */
    public abstract String getRole();

    /** Uses the abstract method - the real role depends on the child class (polymorphism). */
    public String getDetails() {
        return getRole() + ": " + name + " (" + contactNumber + ")";
    }

    @Override
    public String toString() {
        return getDetails();
    }
}
