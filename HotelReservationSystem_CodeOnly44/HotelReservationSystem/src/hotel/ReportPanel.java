package hotel;

import java.awt.BorderLayout;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/** Reports screen (Admin only): income and occupancy, daily or monthly. */
public class ReportPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient HotelManager manager;
    private final JComboBox<String> typeBox = new JComboBox<>(new String[]{"Daily", "Monthly"});
    private final DatePickerField fromPicker = new DatePickerField(LocalDate.now().withDayOfMonth(1));
    private final DatePickerField toPicker = new DatePickerField(LocalDate.now());
    private final DefaultTableModel model = UiStyle.readOnlyModel(new String[]{"Period", "Payments Received",
        "Refunds", "Net Income", "Room-Nights Used", "Room-Nights Available", "Occupancy"});
    private final JTable table = new JTable(model);
    private final JLabel summary = new JLabel(" ");
    private transient ArrayList<ReportService.ReportRow> rows = new ArrayList<>();

    public ReportPanel(HotelManager manager) {
        this.manager = manager;

        setLayout(new BorderLayout(0, 12));
        setBackground(UiStyle.CREAM);
        setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(UiStyle.titleLabel("Income and Occupancy Reports"), BorderLayout.NORTH);
        JButton generate = UiStyle.button("Generate Report", UiStyle.GREEN);
        JButton export = UiStyle.button("Export to CSV", UiStyle.NAVY);
        generate.addActionListener(e -> UiStyle.safely(this, this::generate));
        export.addActionListener(e -> UiStyle.safely(this, this::export));
        typeBox.setFont(UiStyle.BODY_FONT);
        top.add(UiStyle.buttonRow(UiStyle.label("Report:"), typeBox, UiStyle.label("From:"), fromPicker,
                UiStyle.label("To:"), toPicker, generate, export), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        UiStyle.styleTable(table);
        add(new JScrollPane(table), BorderLayout.CENTER);

        summary.setFont(UiStyle.HEADING_FONT);
        summary.setForeground(UiStyle.NAVY);
        JLabel note = UiStyle.label("<html>Income = deposits + payments - refunds received on those dates. "
                + "Occupancy = room-nights used by non-cancelled bookings / (rooms x days).</html>");
        note.setForeground(UiStyle.GRAY);
        JPanel bottom = new JPanel(new BorderLayout(0, 4));
        bottom.setOpaque(false);
        bottom.add(summary, BorderLayout.NORTH);
        bottom.add(note, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
    }

    private void generate() throws ReservationException {
        rows = ReportService.build(manager, fromPicker.getDate("From"), toPicker.getDate("To"),
                "Monthly".equals(typeBox.getSelectedItem()));
        model.setRowCount(0);
        double net = 0;
        double received = 0;
        double refunds = 0;
        long used = 0;
        long available = 0;
        for (ReportService.ReportRow r : rows) {
            model.addRow(new String[]{r.period, Room.formatMoney(r.payments), Room.formatMoney(r.refunds),
                Room.formatMoney(r.getNetIncome()), String.valueOf(r.roomNights), String.valueOf(r.availableNights),
                r.getOccupancyPercent() + " %"});
            received += r.payments;
            refunds += r.refunds;
            net += r.getNetIncome();
            used += r.roomNights;
            available += r.availableNights;
        }
        double occupancy = available == 0 ? 0 : Math.round(used * 1000.0 / available) / 10.0;
        summary.setText("TOTAL: received " + Room.formatMoney(received) + "  |  refunds " + Room.formatMoney(refunds)
                + "  |  net income " + Room.formatMoney(net) + "  |  average occupancy " + occupancy + " %");
    }

    private void export() throws ReservationException {
        if (rows.isEmpty()) {
            throw new ReservationException("Please generate a report first.");
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("hotel-report.csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ReportService.exportCsv(rows, chooser.getSelectedFile());
                UiStyle.showInfo(this, "The report was saved to:\n" + chooser.getSelectedFile().getPath());
            } catch (IOException e) {
                throw new ReservationException("The report could not be saved: " + e.getMessage());
            }
        }
    }

    /** Called by HotelFrame whenever data may have changed. */
    public final void refresh() {
        if (!rows.isEmpty()) {
            try {
                generate();
            } catch (ReservationException e) {
                // keep the old table
            }
        }
    }
}
