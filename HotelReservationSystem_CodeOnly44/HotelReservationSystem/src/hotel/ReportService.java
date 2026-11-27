package hotel;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Income and occupancy reports (daily or monthly).
 *
 *  - Income  = money really received (deposits + payments - refunds) on those dates.
 *  - Occupancy = room-nights used by non-cancelled bookings / (number of rooms x number of days).
 */
public class ReportService {

    /** One line of the report. */
    public static class ReportRow {
        public final String period;
        public final double payments;
        public final double refunds;
        public final long roomNights;
        public final long availableNights;

        ReportRow(String period, double payments, double refunds, long roomNights, long availableNights) {
            this.period = period;
            this.payments = payments;
            this.refunds = refunds;
            this.roomNights = roomNights;
            this.availableNights = availableNights;
        }

        public double getNetIncome() {
            return Math.round((payments - refunds) * 100.0) / 100.0;
        }

        public double getOccupancyPercent() {
            return availableNights == 0 ? 0 : Math.round(roomNights * 1000.0 / availableNights) / 10.0;
        }
    }

    private ReportService() {
    }

    /** Builds the report from "from" to "to" (both days included). */
    public static ArrayList<ReportRow> build(HotelManager manager, LocalDate from, LocalDate to, boolean monthly)
            throws ReservationException {
        if (from == null || to == null) {
            throw new ReservationException("Please choose the From and To dates.");
        }
        if (to.isBefore(from)) {
            throw new ReservationException("The 'To' date cannot be before the 'From' date.");
        }
        if (ChronoUnit.DAYS.between(from, to) > 1100) {
            throw new ReservationException("Please choose a period of 3 years or less.");
        }
        if (!monthly && ChronoUnit.DAYS.between(from, to) > 366) {
            throw new ReservationException("A daily report can cover at most one year. Use 'Monthly' for longer periods.");
        }

        ArrayList<Payment> payments = manager.getAllPayments();
        int rooms = manager.getTotalRooms();
        ArrayList<ReportRow> rows = new ArrayList<>();

        if (!monthly) {
            for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
                rows.add(makeRow(manager, payments, rooms, day.toString(), day, day));
            }
        } else {
            YearMonth month = YearMonth.from(from);
            YearMonth last = YearMonth.from(to);
            while (!month.isAfter(last)) {
                LocalDate start = month.atDay(1).isBefore(from) ? from : month.atDay(1);
                LocalDate end = month.atEndOfMonth().isAfter(to) ? to : month.atEndOfMonth();
                rows.add(makeRow(manager, payments, rooms, month.toString(), start, end));
                month = month.plusMonths(1);
            }
        }
        return rows;
    }

    private static ReportRow makeRow(HotelManager manager, List<Payment> payments, int rooms, String label,
                                     LocalDate start, LocalDate end) {
        double received = 0;
        double refunded = 0;
        for (Payment p : payments) {
            if (!p.getDate().isBefore(start) && !p.getDate().isAfter(end)) {
                if (p.isRefund()) {
                    refunded += p.getAmount();
                } else {
                    received += p.getAmount();
                }
            }
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        long used = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            used += manager.getOccupiedRoomCount(d);
        }
        return new ReportRow(label, Math.round(received * 100.0) / 100.0, Math.round(refunded * 100.0) / 100.0,
                used, (long) rooms * days);
    }

    /** Saves the report as a CSV file that opens in Excel. */
    public static void exportCsv(List<ReportRow> rows, File file) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
            writer.write("period,payments,refunds,netIncome,roomNights,availableNights,occupancyPercent");
            writer.newLine();
            for (ReportRow r : rows) {
                writer.write(r.period + "," + r.payments + "," + r.refunds + "," + r.getNetIncome() + ","
                        + r.roomNights + "," + r.availableNights + "," + r.getOccupancyPercent());
                writer.newLine();
            }
        }
    }
}
