package hotel;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;

/** A panel that paints a hotel picture to fill itself, with an optional dark fade and text on top. */
public class ImagePanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private String imageName;
    private BufferedImage custom; // a picture chosen by the user (overrides imageName)
    private boolean fadeBottom = false;
    private boolean fadeTop = false;
    private String title = null;
    private String subtitle = null;
    private Font titleFont = new Font("Serif", Font.BOLD, 30);
    private Font subtitleFont = new Font("SansSerif", Font.PLAIN, 14);

    public ImagePanel(String imageName) {
        this.imageName = imageName;
        setBackground(UiStyle.NAVY);
    }

    public ImagePanel withText(String title, String subtitle) {
        this.title = title;
        this.subtitle = subtitle;
        this.fadeBottom = true;
        return this;
    }

    /** Darkens the top part so white text on top is easy to read. */
    public ImagePanel withTopFade() {
        this.fadeTop = true;
        return this;
    }

    public ImagePanel withTitleFont(Font font) {
        this.titleFont = font;
        return this;
    }

    public void setImageName(String name) {
        this.imageName = name;
        this.custom = null;
        repaint();
    }

    public void setCustomImage(BufferedImage image) {
        this.custom = image;
        repaint();
    }

    public void setTitle(String text) {
        this.title = text;
        repaint();
    }

    public void setSubtitle(String text) {
        this.subtitle = text;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        BufferedImage picture = custom != null ? HotelImages.coverScale(custom, w, h)
                : HotelImages.cover(imageName, w, h);
        if (picture != null) {
            g.drawImage(picture, 0, 0, null);
        }
        if (fadeTop) {
            g.setPaint(new GradientPaint(0, 0, new Color(10, 16, 30, 200), 0, h * 0.6f, new Color(10, 16, 30, 0)));
            g.fillRect(0, 0, w, h);
        }
        if (fadeBottom) {
            g.setPaint(new GradientPaint(0, h * 0.25f, new Color(0, 0, 0, 0), 0, h, new Color(10, 16, 30, 215)));
            g.fillRect(0, 0, w, h);
        }
        if (title != null) {
            int pad = 22;
            int y = h - pad;
            if (subtitle != null) {
                g.setFont(subtitleFont);
                g.setColor(new Color(0xF3E6C4));
                g.drawString(subtitle, pad, y);
                y -= subtitleFont.getSize() + 8;
            }
            g.setFont(titleFont);
            g.setColor(Color.WHITE);
            g.drawString(title, pad, y);
        }
        g.dispose();
    }
}
