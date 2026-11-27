package hotel;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * ONLINE BOOKING WEBSITE for guests (uses only the JDK's built-in web server).
 *
 * While the hotel program is running and the server is started, guests on the same network
 * (same WiFi) can open  http://<hotel-computer-address>:8080  in a phone or computer browser to:
 *   - search for available rooms,  - reserve a room,  - join the waitlist,  - check a booking's status.
 *
 * The page uses the SAME HotelManager as the desktop program, so every rule (overlaps, guest limits,
 * seasonal prices, VAT ...) is the same. It is meant for a school demo / small hotel network:
 * it has no HTTPS and no online payment.
 */
public class OnlineBookingServer {

    private static final int MAX_BODY_BYTES = 20000;

    private final HotelManager manager;
    private HttpServer server;

    public OnlineBookingServer(HotelManager manager) {
        this.manager = manager;
    }

    /** Starts the website. Port 0 means "any free port" (used by the tests). */
    public synchronized void start(int port) throws IOException {
        if (server != null) {
            return;
        }
        HttpServer created = HttpServer.create(new InetSocketAddress(port), 0);
        created.createContext("/", this::handle);
        created.setExecutor(Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable, "online-booking");
            thread.setDaemon(true); // does not stop the program from closing
            return thread;
        }));
        created.start();
        server = created;
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    public synchronized boolean isRunning() {
        return server != null;
    }

    public synchronized int getPort() {
        return server == null ? -1 : server.getAddress().getPort();
    }

    /** Addresses guests can type into their browser. */
    public static List<String> getLocalAddresses() {
        List<String> result = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (nic.isUp() && !nic.isLoopback()) {
                    for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                        if (address.getAddress().length == 4) { // IPv4 only
                            result.add(address.getHostAddress());
                        }
                    }
                }
            }
        } catch (IOException e) {
            // no network information: only localhost will be shown
        }
        return result;
    }

    // =====================================================================
    //  REQUEST HANDLING
    // =====================================================================

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            Map<String, String> query = parseParams(exchange.getRequestURI().getRawQuery());

            if (path.startsWith("/img/") && method.equals("GET")) {
                sendHotelImage(exchange, path.substring("/img/".length()));
            } else if (path.startsWith("/photo/") && method.equals("GET")) {
                sendPhoto(exchange, path.substring("/photo/".length()));
            } else if ((path.equals("/") || path.equals("/index")) && method.equals("GET")) {
                send(exchange, 200, homePage());
            } else if (path.equals("/search") && method.equals("GET")) {
                send(exchange, 200, searchPage(query));
            } else if (path.equals("/reserve") && method.equals("GET")) {
                send(exchange, 200, reservePage(query));
            } else if (path.equals("/status") && method.equals("GET")) {
                send(exchange, 200, statusPage(query));
            } else if (path.equals("/book") && method.equals("POST")) {
                send(exchange, 200, bookAction(readForm(exchange)));
            } else if (path.equals("/waitlist") && method.equals("POST")) {
                send(exchange, 200, waitlistAction(readForm(exchange)));
            } else {
                send(exchange, 404, page("Not found", "<p>This page does not exist.</p>" + backLink()));
            }
        } catch (BodyTooLargeException e) {
            send(exchange, 413, page("Too much data", "<p>The form data is too large.</p>" + backLink()));
        } catch (RuntimeException e) {
            send(exchange, 500, page("Error", "<p>Something went wrong. Please try again.</p>" + backLink()));
        } finally {
            exchange.close();
        }
    }

    // ---------- pages ----------

    private String homePage() {
        LocalDate today = LocalDate.now();
        String hero = "<section class='hero'><div class='hero-text'><h1>Your perfect stay starts here</h1>"
                + "<p>Book your room online. Comfort, good food and a great view.</p></div>"
                + "<form class='search' action='/search' method='get'>"
                + "<div><label>Check-in</label><input type='date' name='checkin' required min='" + today
                + "' value='" + today + "'></div>"
                + "<div><label>Check-out</label><input type='date' name='checkout' required min='" + today.plusDays(1)
                + "' value='" + today.plusDays(1) + "'></div>"
                + "<div><label>Guests</label><input type='number' name='guests' min='1' max='20' value='1' required></div>"
                + "<button type='submit'>Search rooms</button></form></section>";
        String[] about = {"Cozy and quiet. Perfect for solo travelers.", "Spacious room with a great view for two.",
            "More space, with a bathtub.", "Room for the whole family.",
            "Living area and a city view.", "Panoramic view, butler service."};
        StringBuilder rooms = new StringBuilder("<h2>Our rooms</h2><div class='grid'>");
        for (int i = 0; i < Room.ROOM_TYPES.length; i++) {
            rooms.append(roomTeaser(Room.ROOM_TYPES[i], HotelImages.forRoom(Room.ROOM_TYPES[i], 0), about[i]));
        }
        rooms.append("</div>");
        String facilities = "<h2>Hotel facilities</h2><div class='gallery'>"
                + tile("restaurant", "Restaurant") + tile("rooftop", "Rooftop Lounge") + tile("pool", "Swimming Pool")
                + tile("lobby", "Grand Lobby") + tile("buffet", "Breakfast Buffet") + tile("reception", "Front Desk")
                + "</div>";
        String status = "<h2>Check my booking</h2><form class='card' action='/status' method='get'>"
                + field("Reservation ID", "<input name='id' placeholder='RES-0001' required>")
                + field("Contact number used", "<input name='contact' required>")
                + "<button type='submit'>Check status</button></form>";
        return page("Book a room", hero, rooms.toString() + facilities + status);
    }

    private static String roomTitle(String type) {
        return type.endsWith("Suite") ? type : type + " room";
    }

    private static String typeOptions() {
        StringBuilder sb = new StringBuilder("<option>Any</option>");
        for (String type : Room.ROOM_TYPES) {
            sb.append("<option>").append(esc(type)).append("</option>");
        }
        return sb.toString();
    }

    private static String roomTeaser(String type, String image, String text) {
        return "<div class='card room'><img src='/img/" + image + "' alt='" + esc(type) + " room'>"
                + "<div class='pad'><h3>" + esc(roomTitle(type)) + "</h3><p>" + esc(text) + "</p></div></div>";
    }

    private static String tile(String image, String caption) {
        return "<figure><img src='/img/" + image + "' alt='" + esc(caption) + "'><figcaption>" + esc(caption)
                + "</figcaption></figure>";
    }

    private String searchPage(Map<String, String> q) {
        try {
            LocalDate in = parseDate(q.get("checkin"), "Check-in");
            LocalDate out = parseDate(q.get("checkout"), "Check-out");
            int guests = parseInt(q.get("guests"), "Guests");
            ArrayList<Room> rooms = manager.getAvailableRooms(in, out, guests);
            StringBuilder sb = new StringBuilder("<h2>Available rooms</h2><p>" + esc(in.toString()) + " to "
                    + esc(out.toString()) + " &middot; " + guests + " guest/s</p>");
            if (rooms.isEmpty()) {
                sb.append("<p class='warn'>Sorry, no room is available for these dates. "
                        + "Join the waitlist and we will contact you when one is free.</p>")
                        .append("<form class='card' action='/waitlist' method='post'>")
                        .append(hidden("checkin", in.toString())).append(hidden("checkout", out.toString()))
                        .append(hidden("guests", String.valueOf(guests)))
                        .append(field("Your name", "<input name='name' required maxlength='60'>"))
                        .append(field("Contact number", "<input name='contact' required maxlength='20'>"))
                        .append(field("E-mail (optional)", "<input type='email' name='email' maxlength='80'>"))
                        .append(field("Room type", "<select name='type'>" + typeOptions() + "</select>"))
                        .append("<button type='submit'>Join waitlist</button></form>");
            }
            sb.append("<div class='grid'>");
            for (Room room : rooms) {
                double charge = manager.estimateTotal(room.getRoomNumber(), in, out);
                double vat = manager.getVatPercent();
                double total = Math.round(charge * (1 + vat / 100.0) * 100.0) / 100.0;
                sb.append("<div class='card room'>");
                if (manager.getFileManager().getPhotoFile(room.getPhoto()) != null) {
                    sb.append("<img src='/photo/").append(esc(room.getPhoto())).append("' alt='Room photo'>");
                } else {
                    sb.append("<img src='/img/").append(HotelImages.forRoom(room.getRoomType(), room.getRoomNumber()))
                            .append("' alt='").append(esc(room.getRoomType())).append(" room'>");
                }
                sb.append("<div class='pad'><h3>").append(esc(roomTitle(room.getRoomType()))).append(" ").append(room.getRoomNumber()).append("</h3>")
                        .append("<p>Floor ").append(room.getFloor()).append(" &middot; ").append(room.getBedCount())
                        .append(" bed/s &middot; up to ").append(room.getMaxGuests()).append(" guests</p>");
                if (!room.getAmenities().isEmpty()) {
                    sb.append("<p>").append(esc(room.getAmenities())).append("</p>");
                }
                sb.append("<p class='price'>").append(esc(Room.formatMoney(room.getPricePerNight()))).append(" / night</p>")
                        .append("<p>Total for your stay: <b>").append(esc(Room.formatMoney(total))).append("</b>")
                        .append(vat > 0 ? " (VAT included)" : "").append("</p>")
                        .append("<a class='btn' href='/reserve?room=").append(room.getRoomNumber())
                        .append("&checkin=").append(in).append("&checkout=").append(out)
                        .append("&guests=").append(guests).append("'>Reserve</a></div></div>");
            }
            sb.append("</div>");
            return page("Available rooms", sb.toString() + backLink());
        } catch (ReservationException e) {
            return errorPage(e.getMessage());
        }
    }

    private String reservePage(Map<String, String> q) {
        try {
            LocalDate in = parseDate(q.get("checkin"), "Check-in");
            LocalDate out = parseDate(q.get("checkout"), "Check-out");
            int guests = parseInt(q.get("guests"), "Guests");
            int roomNumber = parseInt(q.get("room"), "Room");
            Room room = manager.findRoom(roomNumber);
            if (room == null) {
                return errorPage("Room " + roomNumber + " does not exist.");
            }
            double total = manager.estimateTotal(roomNumber, in, out);
            return page("Reserve", "<h2>Reserve " + esc(roomTitle(room.getRoomType())) + " " + roomNumber + "</h2>"
                    + "<img class='banner' src='/img/" + HotelImages.forRoom(room.getRoomType(), roomNumber) + "' alt='Room'>"
                    + "<p>" + in + " to " + out + " &middot; " + guests + " guest/s</p>"
                    + "<p>Room charge: <b>" + esc(Room.formatMoney(total)) + "</b> (VAT is added to the final bill)</p>"
                    + "<form class='card' action='/book' method='post'>"
                    + hidden("room", String.valueOf(roomNumber)) + hidden("checkin", in.toString())
                    + hidden("checkout", out.toString()) + hidden("guests", String.valueOf(guests))
                    + field("Your name", "<input name='name' required maxlength='60'>")
                    + field("Contact number", "<input name='contact' required maxlength='20'>")
                    + field("E-mail (optional)", "<input type='email' name='email' maxlength='80'>")
                    + "<button type='submit'>Confirm reservation</button></form>" + backLink());
        } catch (ReservationException e) {
            return errorPage(e.getMessage());
        }
    }

    private String bookAction(Map<String, String> f) {
        try {
            Reservation res = manager.makeOnlineReservation(f.get("name"), f.get("contact"), f.get("email"),
                    parseInt(f.get("guests"), "Guests"), parseInt(f.get("room"), "Room"),
                    parseDate(f.get("checkin"), "Check-in"), parseDate(f.get("checkout"), "Check-out"));
            return page("Reservation confirmed", "<h2>Reservation confirmed!</h2><div class='card'>"
                    + "<p>Your reservation ID is <b class='big'>" + esc(res.getReservationId()) + "</b></p>"
                    + "<p>Room " + res.getRoomNumber() + " &middot; " + res.getCheckInDate() + " to "
                    + res.getCheckOutDate() + " (" + res.getNights() + " night/s)</p>"
                    + "<p>Total: <b>" + esc(Room.formatMoney(res.getGrandTotal())) + "</b></p></div>"
                    + "<p>Please keep your reservation ID. Pay your deposit and balance at the hotel front desk.</p>"
                    + backLink());
        } catch (ReservationException e) {
            return errorPage(e.getMessage());
        }
    }

    private String waitlistAction(Map<String, String> f) {
        try {
            WaitlistEntry entry = manager.addToWaitlist(f.get("name"), f.get("contact"), f.get("email"),
                    f.getOrDefault("type", "Any"), parseDate(f.get("checkin"), "Check-in"),
                    parseDate(f.get("checkout"), "Check-out"), parseInt(f.get("guests"), "Guests"));
            return page("Waitlist", "<h2>You are on the waitlist</h2><div class='card'><p>Waitlist number: <b>"
                    + esc(entry.getId()) + "</b></p></div><p>We will contact you if a room becomes available.</p>"
                    + backLink());
        } catch (ReservationException e) {
            return errorPage(e.getMessage());
        }
    }

    private String statusPage(Map<String, String> q) {
        Reservation res = manager.findReservation(q.get("id"));
        String contact = q.getOrDefault("contact", "").replaceAll("[\\s-]", "");
        // Both the ID and the contact number must match, so strangers cannot browse bookings.
        if (res == null || !res.getGuest().getContactNumber().equals(contact)) {
            return errorPage("No booking was found with that ID and contact number.");
        }
        return page("Booking status", "<h2>Booking " + esc(res.getReservationId()) + "</h2><div class='card'>"
                + "<p>Guest: <b>" + esc(res.getGuest().getName()) + "</b></p>"
                + "<p>Room " + res.getRoomNumber() + " &middot; " + res.getCheckInDate() + " to " + res.getCheckOutDate() + "</p>"
                + "<p>Status: <b>" + esc(res.getStatus()) + "</b></p>"
                + "<p>Total: " + esc(Room.formatMoney(res.getGrandTotal())) + " &middot; Paid: "
                + esc(Room.formatMoney(res.getPaidTotal())) + " &middot; Balance: "
                + esc(Room.formatMoney(Math.max(0, res.getBalance()))) + "</p></div>" + backLink());
    }

    private String errorPage(String message) {
        return page("Sorry", "<h2>Sorry</h2><p class='warn'>" + esc(message) + "</p>" + backLink());
    }

    // ---------- small HTML helpers ----------

    private static String page(String title, String body) {
        return page(title, "", body);
    }

    private static String page(String title, String hero, String body) {
        return "<!DOCTYPE html><html lang='en'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width, initial-scale=1'><title>" + esc(title)
                + " - " + esc(HotelImages.HOTEL_NAME) + "</title><style>"
                + "*{box-sizing:border-box}"
                + "body{font-family:Segoe UI,Arial,sans-serif;background:#FAF7F0;color:#2B2B2B;margin:0}"
                + "header{background:#13213A;padding:14px 22px;display:flex;align-items:center;gap:10px}"
                + "header a{color:#E7C873;font-family:Georgia,serif;font-size:24px;font-weight:bold;text-decoration:none;"
                + "letter-spacing:1px}header span{color:#ccd;font-size:13px;margin-left:auto}"
                + ".hero{position:relative;min-height:380px;display:flex;flex-direction:column;justify-content:flex-end;"
                + "background:linear-gradient(rgba(10,16,30,.15),rgba(10,16,30,.78)),url('/img/pool') center/cover;color:#fff;"
                + "padding:30px 22px}"
                + ".hero-text{max-width:960px;margin:0 auto;width:100%}"
                + ".hero h1{font-family:Georgia,serif;font-size:38px;margin:0 0 6px}.hero p{margin:0 0 20px;font-size:17px;color:#f3e6c4}"
                + ".search{max-width:960px;margin:0 auto;width:100%;background:rgba(255,255,255,.96);border-radius:10px;"
                + "padding:14px;display:grid;grid-template-columns:repeat(3,1fr) auto;gap:12px;align-items:end;color:#2B2B2B}"
                + "main{max-width:960px;margin:0 auto;padding:16px 22px 30px}h2{color:#13213A;font-family:Georgia,serif;"
                + "border-bottom:2px solid #C9A24D;padding-bottom:6px;margin-top:30px}"
                + ".card{background:#fff;border:1px solid #e3d6b3;border-radius:10px;padding:16px;margin:12px 0;"
                + "box-shadow:0 2px 8px rgba(0,0,0,.06)}"
                + ".card.room{padding:0;overflow:hidden;margin:0}.pad{padding:14px 16px 16px}.pad h3{margin:0 0 6px;color:#13213A}"
                + ".grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(280px,1fr));gap:18px}"
                + ".gallery{display:grid;grid-template-columns:repeat(3,1fr);gap:12px}"
                + ".gallery figure{margin:0;position:relative;border-radius:10px;overflow:hidden;height:170px}"
                + ".gallery img{width:100%;height:100%;object-fit:cover;display:block}"
                + ".gallery figcaption{position:absolute;left:0;right:0;bottom:0;padding:22px 12px 8px;color:#fff;"
                + "font-weight:600;background:linear-gradient(transparent,rgba(0,0,0,.7))}"
                + "label{display:block;margin:10px 0 4px;font-weight:600;font-size:14px}"
                + ".search label{margin:0 0 4px}"
                + "input,select{width:100%;padding:10px;font-size:16px;border:1px solid #aaa;border-radius:6px}"
                + "button,.btn{display:inline-block;margin-top:14px;background:#2E7D32;color:#fff;border:0;border-radius:6px;"
                + "padding:11px 20px;font-size:16px;text-decoration:none;cursor:pointer}.search button{margin-top:0}"
                + ".room img{width:100%;height:190px;object-fit:cover;display:block}"
                + ".banner{width:100%;max-height:300px;object-fit:cover;border-radius:10px;margin-bottom:8px}"
                + ".price{color:#13213A;font-size:20px;font-weight:bold}.warn{color:#B3261E}.big{font-size:24px;color:#13213A}"
                + "a{color:#1F3A5F}footer{text-align:center;color:#777;font-size:13px;padding:18px}"
                + "@media(max-width:700px){.search{grid-template-columns:1fr}.gallery{grid-template-columns:repeat(2,1fr)}"
                + ".hero h1{font-size:28px}}"
                + "</style></head><body><header><a href='/'>" + esc(HotelImages.HOTEL_NAME.toUpperCase())
                + "</a><span>Online Booking</span></header>" + hero + "<main>"
                + body + "</main><footer>" + esc(HotelImages.HOTEL_NAME)
                + " &middot; Pay your deposit and balance at the front desk</footer></body></html>";
    }

    private static String field(String label, String inputHtml) {
        return "<label>" + esc(label) + "</label>" + inputHtml;
    }

    private static String hidden(String name, String value) {
        return "<input type='hidden' name='" + esc(name) + "' value='" + esc(value) + "'>";
    }

    private static String backLink() {
        return "<p><a href='/'>&larr; Back to start</a></p>";
    }

    /** Makes text safe to put inside HTML, so nobody can inject scripts through the forms. */
    static String esc(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    // ---------- request / response helpers ----------

    private static class BodyTooLargeException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private static Map<String, String> readForm(HttpExchange exchange) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream in = exchange.getRequestBody()) {
            byte[] chunk = new byte[2048];
            int read;
            while ((read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
                if (buffer.size() > MAX_BODY_BYTES) {
                    throw new BodyTooLargeException();
                }
            }
        }
        return parseParams(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
    }

    static Map<String, String> parseParams(String raw) {
        Map<String, String> result = new HashMap<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            String value = eq < 0 ? "" : pair.substring(eq + 1);
            try {
                result.put(URLDecoder.decode(key, "UTF-8"), URLDecoder.decode(value, "UTF-8"));
            } catch (IOException | IllegalArgumentException e) {
                // ignore a badly encoded pair
            }
        }
        return result;
    }

    private static LocalDate parseDate(String text, String name) throws ReservationException {
        try {
            return LocalDate.parse(text == null ? "" : text.trim());
        } catch (DateTimeParseException e) {
            throw new ReservationException(name + " date is not valid.");
        }
    }

    private static int parseInt(String text, String name) throws ReservationException {
        try {
            return Integer.parseInt(text == null ? "" : text.trim());
        } catch (NumberFormatException e) {
            throw new ReservationException(name + " must be a whole number.");
        }
    }

    private static void send(HttpExchange exchange, int status, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'none'; style-src 'unsafe-inline'; img-src 'self'; form-action 'self'");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void sendHotelImage(HttpExchange exchange, String name) throws IOException {
        byte[] bytes = HotelImages.bytes(name);
        if (bytes == null) {
            send(exchange, 404, page("Not found", "<p>Picture not found.</p>"));
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", "image/jpeg");
        exchange.getResponseHeaders().set("Cache-Control", "public, max-age=86400");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void sendPhoto(HttpExchange exchange, String name) throws IOException {
        java.io.File file = manager.getFileManager().getPhotoFile(name);
        if (file == null) {
            send(exchange, 404, page("Not found", "<p>Photo not found.</p>"));
            return;
        }
        String lower = name.toLowerCase();
        String type = lower.endsWith(".png") ? "image/png" : lower.endsWith(".gif") ? "image/gif" : "image/jpeg";
        byte[] bytes = Files.readAllBytes(file.toPath());
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
