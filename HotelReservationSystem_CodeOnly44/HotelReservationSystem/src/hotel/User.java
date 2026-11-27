package hotel;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * A person who can log in to the system (Admin or Receptionist).
 *
 * The password is NEVER stored. We store a random "salt" and a "hash"
 * (PBKDF2 with SHA-256). To check a login, we hash the typed password
 * with the same salt and compare the two hashes.
 */
public class User implements CsvRecord {

    public static final String ADMIN = "Admin";
    public static final String RECEPTIONIST = "Receptionist";
    public static final String[] ROLES = {ADMIN, RECEPTIONIST};

    private static final int ITERATIONS = 10000;

    private String username;
    private String role;
    private String salt;          // Base64 text
    private String passwordHash;  // Base64 text

    /** Creates a NEW user with a fresh salt. */
    public User(String username, String password, String role) {
        setUsername(username);
        setRole(role);
        setPassword(password);
    }

    /** Used when loading from the file (the password is already hashed). */
    private User(String username, String role, String salt, String passwordHash) {
        setUsername(username);
        setRole(role);
        Base64.getDecoder().decode(salt);          // throws IllegalArgumentException if not valid
        Base64.getDecoder().decode(passwordHash);
        this.salt = salt;
        this.passwordHash = passwordHash;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        if (username == null || !username.trim().toLowerCase().matches("[a-z0-9_]{3,20}")) {
            throw new IllegalArgumentException(
                    "Username must be 3-20 characters: letters, numbers or underscore only.");
        }
        this.username = username.trim().toLowerCase();
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        for (String allowed : ROLES) {
            if (allowed.equalsIgnoreCase(role == null ? "" : role.trim())) {
                this.role = allowed;
                return;
            }
        }
        throw new IllegalArgumentException("Role must be Admin or Receptionist.");
    }

    public boolean isAdmin() {
        return ADMIN.equals(role);
    }

    /** Validates the new password, makes a new salt and stores only the hash. */
    public final void setPassword(String password) {
        if (password == null || password.length() < 6 || password.length() > 64) {
            throw new IllegalArgumentException("Password must be 6 to 64 characters long.");
        }
        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        this.salt = Base64.getEncoder().encodeToString(saltBytes);
        this.passwordHash = hash(password, saltBytes);
    }

    public boolean checkPassword(String password) {
        if (password == null) {
            return false;
        }
        String attempt = hash(password, Base64.getDecoder().decode(salt));
        return MessageDigest.isEqual(attempt.getBytes(), passwordHash.getBytes());
    }

    private static String hash(String password, byte[] saltBytes) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), saltBytes, ITERATIONS, 256);
            byte[] bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(bytes);
        } catch (Exception e) {
            throw new IllegalStateException("Password hashing is not available on this computer.");
        }
    }

    @Override
    public String toCsv() {
        return username + "," + role + "," + salt + "," + passwordHash;
    }

    public static User fromCsv(String line) {
        String[] p = line.split(",", -1);
        if (p.length != 4) {
            throw new IllegalArgumentException("Expected 4 fields but found " + p.length + ".");
        }
        return new User(p[0], p[1], p[2].trim(), p[3].trim());
    }

    @Override
    public String toString() {
        return username + " (" + role + ")";
    }
}
