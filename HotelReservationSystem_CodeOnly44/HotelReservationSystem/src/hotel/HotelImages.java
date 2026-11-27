package hotel;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * The hotel pictures. They are stored inside the program (folder hotel/img), so they are
 * available when running from the jar, VS Code or the source folder.
 */
public final class HotelImages {

    public static final String HOTEL_NAME = "Grand Horizon Hotel";

    /** All picture names that exist (also the whitelist for the web server). */
    public static final String[] ALL = {
        "reception", "pool-night", "room-night", "single-1", "hallway", "deluxe-3", "buffet-2", "rooftop",
        "lobby", "buffet", "lobby-2", "bath-2", "single-2", "bath", "double-1", "pool", "deluxe-1",
        "double-2", "deluxe-2", "restaurant", "deluxe-4", "deluxe-5", "deluxe-6"
    };

    private static final String[] SINGLE = {"single-1", "single-2"};
    private static final String[] DOUBLE = {"double-1", "double-2"};
    private static final String[] DELUXE = {"deluxe-1", "deluxe-2"};
    private static final String[] FAMILY = {"deluxe-4", "deluxe-6"};
    private static final String[] SUITE = {"deluxe-3", "deluxe-5"};
    private static final String[] PRESIDENTIAL = {"room-night"};

    private static final Map<String, BufferedImage> ORIGINALS = new HashMap<>();
    private static final Map<String, byte[]> BYTES = new HashMap<>();
    private static final Map<String, BufferedImage> SCALED = new HashMap<>();

    private HotelImages() {
    }

    public static boolean exists(String name) {
        for (String known : ALL) {
            if (known.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** The picture name for a room: depends on the room type; rooms of one type get different pictures. */
    public static String forRoom(String roomType, int roomNumber) {
        String type = roomType == null ? "" : roomType.trim().toLowerCase();
        String[] list = SINGLE;
        if (type.startsWith("pre")) {
            list = PRESIDENTIAL;
        } else if (type.startsWith("sui")) {
            list = SUITE;
        } else if (type.startsWith("fam")) {
            list = FAMILY;
        } else if (type.startsWith("del") || type.startsWith("lux")) {
            list = DELUXE;
        } else if (type.startsWith("dou") || type.startsWith("twin")) {
            list = DOUBLE;
        }
        return list[Math.abs(roomNumber) % list.length];
    }

    /** The raw JPEG bytes (for the website), or null if the name is unknown. */
    public static synchronized byte[] bytes(String name) {
        if (!exists(name)) {
            return null;
        }
        if (!BYTES.containsKey(name)) {
            byte[] data = null;
            try (InputStream in = HotelImages.class.getResourceAsStream("/hotel/img/" + name + ".jpg")) {
                if (in != null) {
                    data = in.readAllBytes();
                }
            } catch (IOException e) {
                data = null;
            }
            if (data == null) { // not packed with the program (some editors): look in the source folder
                for (String folder : new String[]{"src/hotel/img/", "hotel/img/", "img/"}) {
                    java.io.File file = new java.io.File(folder + name + ".jpg");
                    if (file.isFile()) {
                        try {
                            data = java.nio.file.Files.readAllBytes(file.toPath());
                            break;
                        } catch (IOException e) {
                            data = null;
                        }
                    }
                }
            }
            BYTES.put(name, data);
        }
        return BYTES.get(name);
    }

    /** The full-size picture, or null if it cannot be loaded. */
    public static synchronized BufferedImage get(String name) {
        if (!ORIGINALS.containsKey(name)) {
            BufferedImage image = null;
            byte[] data = bytes(name);
            if (data != null) {
                try {
                    image = ImageIO.read(new java.io.ByteArrayInputStream(data));
                } catch (IOException e) {
                    image = null;
                }
            }
            ORIGINALS.put(name, image);
        }
        return ORIGINALS.get(name);
    }

    /** The picture scaled to fill w x h (the extra part is cropped, like CSS "cover"). Cached. */
    public static synchronized BufferedImage cover(String name, int w, int h) {
        BufferedImage src = get(name);
        if (src == null || w <= 0 || h <= 0) {
            return null;
        }
        String key = name + ":" + w + "x" + h;
        BufferedImage cached = SCALED.get(key);
        if (cached == null) {
            cached = coverScale(src, w, h);
            if (SCALED.size() > 80) {
                SCALED.clear();
            }
            SCALED.put(key, cached);
        }
        return cached;
    }

    /** Scales any image to fill w x h, cropping the extra part (keeps the middle). */
    public static BufferedImage coverScale(BufferedImage src, int w, int h) {
        double scale = Math.max((double) w / src.getWidth(), (double) h / src.getHeight());
        BufferedImage current = src;
        // shrink in steps for a smooth result
        double remaining = scale;
        while (remaining < 0.5) {
            int nw = Math.max(1, current.getWidth() / 2);
            int nh = Math.max(1, current.getHeight() / 2);
            current = draw(current, nw, nh, 0, 0, nw, nh);
            remaining *= 2;
        }
        int sw = (int) Math.ceil(current.getWidth() * remaining);
        int sh = (int) Math.ceil(current.getHeight() * remaining);
        BufferedImage big = draw(current, sw, sh, 0, 0, sw, sh);
        int x = Math.max(0, (sw - w) / 2);
        int y = Math.max(0, (sh - h) / 2);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(big, 0, 0, w, h, x, y, x + w, y + h, null);
        g.dispose();
        return out;
    }

    private static BufferedImage draw(BufferedImage src, int w, int h, int x, int y, int cw, int ch) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, x, y, cw, ch, null);
        g.dispose();
        return out;
    }
}
