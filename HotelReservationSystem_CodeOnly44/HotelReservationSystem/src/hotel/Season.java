package hotel;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * A pricing season. During the season (start and end dates INCLUDED) every room price is
 * multiplied by percent/100. Example: "Christmas", 2026-12-20 to 2027-01-05, 150 = +50%.
 */
public class Season implements CsvRecord {

    private String name;
    private LocalDate startDate;
    private LocalDate endDate;
    private int percent;

    public Season(String name, LocalDate startDate, LocalDate endDate, int percent) {
        String cleaned = name == null ? "" : name.replace(',', ' ').trim();
        if (cleaned.isEmpty() || cleaned.length() > 30) {
            throw new IllegalArgumentException("Season name is required (up to 30 characters).");
        }
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("Season start and end dates are required.");
        }
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("The season end date cannot be before the start date.");
        }
        if (percent < 10 || percent > 500) {
            throw new IllegalArgumentException("Price percent must be between 10 and 500 (100 = normal price).");
        }
        this.name = cleaned;
        this.startDate = startDate;
        this.endDate = endDate;
        this.percent = percent;
    }

    public String getName() {
        return name;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public int getPercent() {
        return percent;
    }

    public boolean contains(LocalDate date) {
        return !date.isBefore(startDate) && !date.isAfter(endDate);
    }

    public boolean overlaps(Season other) {
        return !other.endDate.isBefore(startDate) && !endDate.isBefore(other.startDate);
    }

    @Override
    public String toCsv() {
        return name + "," + startDate + "," + endDate + "," + percent;
    }

    public static Season fromCsv(String line) {
        String[] p = line.split(",", -1);
        if (p.length != 4) {
            throw new IllegalArgumentException("Expected 4 fields but found " + p.length + ".");
        }
        try {
            return new Season(p[0], LocalDate.parse(p[1].trim()), LocalDate.parse(p[2].trim()),
                    Integer.parseInt(p[3].trim()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Percent is not a valid number.");
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("A date is not in the format yyyy-MM-dd.");
        }
    }
}
