package com.fliphelper;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.AsyncBufferedImage;

class OffersView extends JPanel
{
    private final ItemManager itemManager;

    OffersView(ItemManager itemManager)
    {
        this.itemManager = itemManager;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    }

    void setOffers(List<OfferInfo> offers)
    {
        removeAll();
        for (OfferInfo info : offers)
        {
            add(info.empty ? emptyCard(info) : card(info));
            add(Box.createRigidArea(new Dimension(0, 6)));
        }
        revalidate();
        repaint();
    }

    private JPanel emptyCard(OfferInfo info)
    {
        JPanel card = shell(ColorScheme.MEDIUM_GRAY_COLOR);
        JLabel label = new JLabel("Slot " + info.slot + " • empty");
        label.setFont(FontManager.getRunescapeSmallFont());
        label.setForeground(ColorScheme.MEDIUM_GRAY_COLOR);
        card.add(label, BorderLayout.CENTER);
        return card;
    }

    private JPanel card(OfferInfo info)
    {
        Color accent = color(info.level);
        JPanel card = shell(accent);

        JLabel icon = new JLabel();
        icon.setPreferredSize(new Dimension(36, 32));
        AsyncBufferedImage image = itemManager.getImage(info.itemId);
        image.addTo(icon);
        card.add(icon, BorderLayout.WEST);

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(label(String.format("Slot %d • %s %s", info.slot, info.buy ? "Buying" : "Selling", info.name),
            Color.WHITE, FontManager.getRunescapeBoldFont()));
        text.add(label(String.format("%,d at %,d gp", info.total, info.price),
            ColorScheme.LIGHT_GRAY_COLOR, FontManager.getRunescapeSmallFont()));

        JProgressBar bar = new JProgressBar(0, (int) Math.max(1, Math.min(Integer.MAX_VALUE, info.total)));
        bar.setValue((int) Math.min(Integer.MAX_VALUE, info.sold));
        bar.setStringPainted(true);
        bar.setString(info.status);
        bar.setForeground(accent);
        bar.setAlignmentX(Component.LEFT_ALIGNMENT);
        bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 16));
        text.add(Box.createVerticalStrut(3));
        text.add(bar);

        if (!info.advice.isEmpty())
        {
            text.add(label("<html>" + info.advice + "</html>", accent, FontManager.getRunescapeSmallFont()));
        }
        card.add(text, BorderLayout.CENTER);
        return card;
    }

    private static JPanel shell(Color accent)
    {
        JPanel card = new JPanel(new BorderLayout(8, 0))
        {
            @Override
            public Dimension getMaximumSize()
            {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 3, 0, 0, accent),
            BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        return card;
    }

    private static Color color(int level)
    {
        switch (level)
        {
            case 1: return ColorScheme.PROGRESS_INPROGRESS_COLOR;
            case 2: return ColorScheme.PROGRESS_COMPLETE_COLOR;
            case 3: return ColorScheme.MEDIUM_GRAY_COLOR;
            default: return ColorScheme.BRAND_ORANGE;
        }
    }

    private static JLabel label(String text, Color color, Font font)
    {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(font);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }
}
