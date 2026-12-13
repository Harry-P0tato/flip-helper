package com.fliphelper;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

class ProfitView extends JPanel
{
    private final Runnable resetSession;

    ProfitView(Runnable resetSession)
    {
        this.resetSession = resetSession;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setSummary(null);
    }

    void setSummary(ProfitSummary s)
    {
        removeAll();
        if (s == null || (s.sales == 0 && s.allTime == 0))
        {
            add(note("No completed flips recorded yet. Profit appears here once you sell something you bought "
                + "while this plugin was running."));
            add(Box.createVerticalStrut(8));
            add(resetButton());
            revalidate();
            repaint();
            return;
        }

        JPanel stats = new JPanel();
        stats.setOpaque(false);
        stats.setLayout(new BoxLayout(stats, BoxLayout.Y_AXIS));
        stats.setAlignmentX(Component.LEFT_ALIGNMENT);
        stats.add(row("Session profit", signed(s.session), tone(s.session)));
        stats.add(row("GP per hour", signed(Math.round(s.gpPerHour)), tone(Math.round(s.gpPerHour))));
        stats.add(row("Last 24 hours", signed(s.last24h), tone(s.last24h)));
        stats.add(row("All time", signed(s.allTime), tone(s.allTime)));
        stats.add(row("Sales logged", String.valueOf(s.sales), Color.WHITE));
        add(stats);
        add(Box.createVerticalStrut(6));
        add(resetButton());

        if (!s.top.isEmpty())
        {
            add(heading("Top items"));
            for (ProfitSummary.ItemProfit item : s.top)
            {
                add(row(item.name, signed(item.profit), tone(item.profit)));
            }
        }
        if (!s.recent.isEmpty())
        {
            add(heading("Recent sales"));
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("h:mm a").withZone(ZoneId.systemDefault());
            for (ProfitSummary.Match m : s.recent)
            {
                add(row(String.format("%s • %,d x %s", fmt.format(Instant.ofEpochMilli(m.time)), m.qty, m.name),
                    signed(m.profit), tone(m.profit)));
            }
        }
        add(Box.createVerticalStrut(6));
        add(note("Profit matches each sale to your earlier buys, oldest first, after the 2% tax. "
            + "Trades made without this plugin running are not counted."));
        revalidate();
        repaint();
    }

    private JButton resetButton()
    {
        JButton reset = new JButton("Reset session");
        reset.setFocusPainted(false);
        reset.setAlignmentX(Component.LEFT_ALIGNMENT);
        reset.addActionListener(e -> resetSession.run());
        return reset;
    }

    private static JPanel row(String left, String right, Color color)
    {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        JLabel l = new JLabel(left);
        l.setFont(FontManager.getRunescapeSmallFont());
        l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        JLabel r = new JLabel(right);
        r.setFont(FontManager.getRunescapeBoldFont());
        r.setForeground(color);
        row.add(l, BorderLayout.CENTER);
        row.add(r, BorderLayout.EAST);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    private static JLabel heading(String text)
    {
        JLabel h = new JLabel(text);
        h.setFont(FontManager.getRunescapeBoldFont());
        h.setForeground(ColorScheme.BRAND_ORANGE);
        h.setAlignmentX(Component.LEFT_ALIGNMENT);
        h.setBorder(BorderFactory.createEmptyBorder(10, 0, 4, 0));
        return h;
    }

    private static JLabel note(String text)
    {
        JLabel n = new JLabel("<html>" + text + "</html>");
        n.setFont((Font) FontManager.getRunescapeSmallFont());
        n.setForeground(ColorScheme.MEDIUM_GRAY_COLOR);
        n.setAlignmentX(Component.LEFT_ALIGNMENT);
        return n;
    }

    private static String signed(long value)
    {
        return (value > 0 ? "+" : "") + FlipCard.compact(value) + " gp";
    }

    private static Color tone(long value)
    {
        return value > 0 ? ColorScheme.PROGRESS_COMPLETE_COLOR
            : value < 0 ? ColorScheme.PROGRESS_ERROR_COLOR : Color.WHITE;
    }
}
