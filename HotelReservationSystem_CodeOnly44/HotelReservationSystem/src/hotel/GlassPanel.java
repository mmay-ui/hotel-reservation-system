package hotel;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JPanel;

/** A rounded, see-through white panel (like frosted glass) that sits on top of a picture. */
public class GlassPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final int alpha;
    private final int radius;

    public GlassPanel(int alpha, int radius) {
        this.alpha = alpha;
        this.radius = radius;
        setOpaque(false);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(255, 255, 255, alpha));
        g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        g.setColor(new Color(255, 255, 255, Math.min(255, alpha + 40)));
        g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        g.dispose();
        super.paintComponent(graphics);
    }
}
