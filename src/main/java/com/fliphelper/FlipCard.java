package com.fliphelper;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.AsyncBufferedImage;

class FlipCard extends JPanel
{
    private static final Color HOVER = new Color(52, 52, 52);

    FlipCard(Flip flip, ItemManager itemManager)
    {
        Color accent = accent(flip.trend);
        setLayout(new BorderLayout(8, 0));
        setBackground(ColorScheme.DARKER_GRAY_COLOR);
        setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 3, 0, 0, accent),
            BorderFactory.createEmptyBorder(8, 8, 8, 8)));

        JLabel icon = new JLabel();
        icon.setPreferredSize(new Dimension(36, 32));
        AsyncBufferedImage image = itemManager.getImage(flip.id);
        image.addTo(icon);
        add(icon, BorderLayout.WEST);

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));

        text.add(label(flip.name, Color.WHITE, FontManager.getRunescapeBoldFont()));
        text.add(label(String.format("Buy %,d  →  Sell %,d", flip.buy, flip.sell),
            ColorScheme.LIGHT_GRAY_COLOR, FontManager.getRunescapeSmallFont()));
        text.add(label("+" + compact(flip.profit) + " gp  (~" + compact(Math.round(flip.gpPerHour)) + "/hr)",
            ColorScheme.PROGRESS_COMPLETE_COLOR, FontManager.getRunescapeBoldFont()));
        text.add(label(String.format("%,d items • %.1f%% ROI • %s",
            flip.qty, flip.roi, flip.trend.name().charAt(0) + flip.trend.name().substring(1).toLowerCase()),
            accent, FontManager.getRunescapeSmallFont()));
        text.add(riskLabel(flip.risk));
        if (flip.limitLeft >= 0)
        {
            String reset = flip.resetMs > 0 ? " • resets in " + FlipHelperPlugin.duration(flip.resetMs) : "";
            text.add(label(String.format("Limit: %,d left%s", flip.limitLeft, reset),
                ColorScheme.LIGHT_GRAY_COLOR, FontManager.getRunescapeSmallFont()));
        }
        for (String warning : flip.warnings)
        {
            text.add(label("⚠ " + warning, ColorScheme.PROGRESS_INPROGRESS_COLOR, FontManager.getRunescapeSmallFont()));
        }

        JPanel links = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        links.setOpaque(false);
        links.setAlignmentX(LEFT_ALIGNMENT);
        links.add(link("Copy buy", String.valueOf(flip.buy)));
        links.add(link("Copy sell", String.valueOf(flip.sell)));
        links.add(link("Copy qty", String.valueOf(flip.qty)));
        links.setMaximumSize(new Dimension(Integer.MAX_VALUE, links.getPreferredSize().height + 4));
        text.add(links);
        add(text, BorderLayout.CENTER);

        StringBuilder tip = new StringBuilder(String.format(
            "<html>%s<br>Margin after tax: %,d each<br>Total profit: %,d gp", flip.name, flip.margin, flip.profit));
        if (flip.risk != null)
        {
            tip.append("<br><br>Risk ").append(flip.risk.score).append(" / 100");
            for (String note : flip.risk.notes)
            {
                tip.append("<br>• ").append(note);
            }
        }
        setToolTipText(tip.append("</html>").toString());

        addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseEntered(MouseEvent e)
            {
                setBackground(HOVER);
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
                setBackground(ColorScheme.DARKER_GRAY_COLOR);
            }
        });
    }

    @Override
    public Dimension getMaximumSize()
    {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    private static JLabel link(String caption, String value)
    {
        JLabel label = new JLabel(caption);
        label.setFont(FontManager.getRunescapeSmallFont());
        label.setForeground(ColorScheme.BRAND_ORANGE);
        label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        label.setBorder(BorderFactory.createEmptyBorder(3, 0, 0, 10));
        label.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                try
                {
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(value), null);
                    label.setText("Copied " + value);
                }
                catch (IllegalStateException ex)
                {
                    label.setText("Copy failed");
                }
                Timer timer = new Timer(1500, ev -> label.setText(caption));
                timer.setRepeats(false);
                timer.start();
            }
        });
        return label;
    }

    private static JLabel riskLabel(Risk risk)
    {
        if (risk == null)
        {
            return label("Risk: scoring...", ColorScheme.MEDIUM_GRAY_COLOR, FontManager.getRunescapeSmallFont());
        }
        Color color = risk.level == Risk.Level.LOW ? ColorScheme.PROGRESS_COMPLETE_COLOR
            : risk.level == Risk.Level.MEDIUM ? ColorScheme.PROGRESS_INPROGRESS_COLOR
            : ColorScheme.PROGRESS_ERROR_COLOR;
        String level = risk.level.name().charAt(0) + risk.level.name().substring(1).toLowerCase();
        return label(String.format("Risk %d • %s", risk.score, level), color, FontManager.getRunescapeBoldFont());
    }

    private static JLabel label(String text, Color color, Font font)
    {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(font);
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private static Color accent(Flip.Trend trend)
    {
        switch (trend)
        {
            case RISING: return ColorScheme.PROGRESS_COMPLETE_COLOR;
            case FALLING: return ColorScheme.PROGRESS_ERROR_COLOR;
            case FLAT: return ColorScheme.BRAND_ORANGE;
            default: return ColorScheme.MEDIUM_GRAY_COLOR;
        }
    }

    static String compact(long value)
    {
        long abs = Math.abs(value);
        if (abs >= 1_000_000_000L) return String.format("%.2fB", value / 1e9);
        if (abs >= 1_000_000L) return String.format("%.2fM", value / 1e6);
        if (abs >= 10_000L) return String.format("%.1fK", value / 1e3);
        return String.format("%,d", value);
    }
}
