package com.fliphelper;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

class FlipHelperPanel extends PluginPanel
{
    private final ItemManager itemManager;
    private final BiConsumer<Integer, FlipHelperConfig.RiskFilter> onFilterChanged;
    private final JLabel status = new JLabel("Loading prices...");
    private final JPanel list = new JPanel();
    private final JPanel body = new JPanel(new BorderLayout());
    private final JPanel flipsPage = new JPanel();
    private final OffersView offersView;
    private final ProfitView profitView;
    private final JSpinner minProfitSpinner;
    private final JComboBox<FlipHelperConfig.RiskFilter> riskBox;
    private final JComboBox<String> sortBox = new JComboBox<>(new String[]{"GP/hr (risk-adjusted)", "GP/hr (raw)", "Profit per flip"});

    private List<Flip> all = Collections.emptyList();
    private long cash;
    private boolean cashFromInventory;
    private int freeSlots;
    private int totalSlots = 8;
    private int limit = 15;
    private boolean scoring;
    private String updated = "";

    FlipHelperPanel(ItemManager itemManager, Runnable refresh, Runnable resetSession, int minProfit,
                    FlipHelperConfig.RiskFilter maxRisk, BiConsumer<Integer, FlipHelperConfig.RiskFilter> onFilterChanged)
    {
        this.itemManager = itemManager;
        this.onFilterChanged = onFilterChanged;
        this.offersView = new OffersView(itemManager);
        this.profitView = new ProfitView(resetSession);
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        setBackground(ColorScheme.DARK_GRAY_COLOR);

        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("Flip Helper");
        title.setFont(FontManager.getRunescapeBoldFont().deriveFont(18f));
        title.setForeground(ColorScheme.BRAND_ORANGE);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        status.setFont(FontManager.getRunescapeSmallFont());
        status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        status.setAlignmentX(Component.LEFT_ALIGNMENT);

        JToggleButton flipsTab = tab("Flips");
        JToggleButton offersTab = tab("Offers");
        JToggleButton profitTab = tab("Profit");
        ButtonGroup group = new ButtonGroup();
        group.add(flipsTab);
        group.add(offersTab);
        group.add(profitTab);
        flipsTab.setSelected(true);
        flipsTab.addActionListener(e -> show(flipsPage));
        offersTab.addActionListener(e -> show(offersView));
        profitTab.addActionListener(e -> show(profitView));

        JPanel tabs = new JPanel(new GridLayout(1, 3, 4, 0));
        tabs.setOpaque(false);
        tabs.setAlignmentX(Component.LEFT_ALIGNMENT);
        tabs.add(flipsTab);
        tabs.add(offersTab);
        tabs.add(profitTab);
        tabs.setMaximumSize(new Dimension(Integer.MAX_VALUE, tabs.getPreferredSize().height));

        header.add(title);
        header.add(Box.createVerticalStrut(2));
        header.add(status);
        header.add(Box.createVerticalStrut(8));
        header.add(tabs);
        header.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, ColorScheme.MEDIUM_GRAY_COLOR),
            BorderFactory.createEmptyBorder(0, 0, 8, 0)));

        // Flips page: filter menu, refresh, cards
        minProfitSpinner = new JSpinner(new SpinnerNumberModel(Integer.valueOf(minProfit), Integer.valueOf(0),
            Integer.valueOf(2_000_000_000), Integer.valueOf(100_000)));
        minProfitSpinner.setEditor(new JSpinner.NumberEditor(minProfitSpinner, "#,##0"));
        riskBox = new JComboBox<>(FlipHelperConfig.RiskFilter.values());
        riskBox.setSelectedItem(maxRisk);

        JPanel filters = new JPanel(new GridLayout(3, 2, 6, 6));
        filters.setOpaque(false);
        filters.setAlignmentX(Component.LEFT_ALIGNMENT);
        filters.add(small("Min profit (gp)"));
        filters.add(minProfitSpinner);
        filters.add(small("Max risk"));
        filters.add(riskBox);
        filters.add(small("Sort by"));
        filters.add(sortBox);
        filters.setMaximumSize(new Dimension(Integer.MAX_VALUE, filters.getPreferredSize().height));
        minProfitSpinner.addChangeListener(e -> filtersChanged());
        riskBox.addActionListener(e -> filtersChanged());
        sortBox.addActionListener(e -> render());

        JButton button = new JButton("Refresh");
        button.setFocusPainted(false);
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.addActionListener(e -> refresh.run());

        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setAlignmentX(Component.LEFT_ALIGNMENT);

        flipsPage.setOpaque(false);
        flipsPage.setLayout(new BoxLayout(flipsPage, BoxLayout.Y_AXIS));
        flipsPage.add(filters);
        flipsPage.add(Box.createVerticalStrut(8));
        flipsPage.add(button);
        flipsPage.add(Box.createVerticalStrut(8));
        flipsPage.add(list);

        body.setOpaque(false);
        body.add(flipsPage, BorderLayout.NORTH);

        add(header, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
    }

    private static JToggleButton tab(String text)
    {
        JToggleButton b = new JToggleButton(text);
        b.setFocusPainted(false);
        return b;
    }

    private void show(JComponent page)
    {
        body.removeAll();
        body.add(page, BorderLayout.NORTH);
        body.revalidate();
        body.repaint();
    }

    void setFlips(List<Flip> flips, long cash, boolean cashFromInventory, int freeSlots, int totalSlots,
                  int limit, boolean scoring)
    {
        this.all = new ArrayList<>(flips);
        this.cash = cash;
        this.cashFromInventory = cashFromInventory;
        this.freeSlots = freeSlots;
        this.totalSlots = totalSlots;
        this.limit = limit;
        this.scoring = scoring;
        if (!scoring || updated.isEmpty())
        {
            this.updated = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"));
        }
        render();
    }

    void setOffers(List<OfferInfo> offers, int freeSlots, int totalSlots)
    {
        this.freeSlots = freeSlots;
        this.totalSlots = totalSlots;
        offersView.setOffers(offers);
        updateStatus(-1);
    }

    void setProfit(ProfitSummary summary)
    {
        profitView.setSummary(summary);
    }

    void setError(String text)
    {
        list.removeAll();
        message(text, ColorScheme.PROGRESS_ERROR_COLOR);
        status.setText("Update failed");
        refreshView();
    }

    private void filtersChanged()
    {
        onFilterChanged.accept(minProfit(), risk());
        render();
    }

    private int minProfit()
    {
        return ((Number) minProfitSpinner.getValue()).intValue();
    }

    private FlipHelperConfig.RiskFilter risk()
    {
        return (FlipHelperConfig.RiskFilter) riskBox.getSelectedItem();
    }

    private boolean passes(Flip flip)
    {
        if (flip.profit < minProfit())
        {
            return false;
        }
        Risk risk = flip.risk;
        if (risk == null)
        {
            return true;
        }
        switch (risk())
        {
            case LOW: return risk.level == Risk.Level.LOW;
            case MEDIUM: return risk.level != Risk.Level.HIGH;
            default: return true;
        }
    }

    private void render()
    {
        list.removeAll();
        List<Flip> ranked = new ArrayList<>(all);
        int mode = sortBox.getSelectedIndex();
        ranked.sort(Comparator.comparingDouble((Flip f) -> mode == 1 ? f.gpPerHour : mode == 2 ? (double) f.profit : f.rank()).reversed());
        int shown = 0;
        for (Flip flip : ranked)
        {
            if (shown >= limit)
            {
                break;
            }
            if (passes(flip))
            {
                list.add(new FlipCard(flip, itemManager));
                list.add(Box.createRigidArea(new Dimension(0, 6)));
                shown++;
            }
        }
        if (shown == 0 && !all.isEmpty())
        {
            message("No flips meet your filters. Lower the minimum profit or allow more risk.", ColorScheme.LIGHT_GRAY_COLOR);
        }
        else if (all.isEmpty())
        {
            message("No flips match your settings.", ColorScheme.LIGHT_GRAY_COLOR);
        }
        updateStatus(shown);
        refreshView();
    }

    private void updateStatus(int shown)
    {
        String slots = String.format("%d/%d slots free", freeSlots, totalSlots);
        String cashText = FlipCard.compact(cash) + (cashFromInventory ? " (inventory)" : "");
        if (shown < 0)
        {
            status.setText(String.format("<html>cash %s<br>%s</html>", cashText, slots));
            return;
        }
        status.setText(String.format("<html>%d of %d flips \u2022 %s<br>cash %s \u2022 %s</html>", shown, all.size(),
            scoring ? "scoring risk..." : "updated " + updated, cashText, slots));
    }

    private static JLabel small(String text)
    {
        JLabel label = new JLabel(text);
        label.setFont(FontManager.getRunescapeSmallFont());
        label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        return label;
    }

    private void message(String text, Color color)
    {
        JLabel label = new JLabel("<html>" + text + "</html>");
        label.setForeground(color);
        label.setFont(FontManager.getRunescapeSmallFont());
        label.setBorder(BorderFactory.createEmptyBorder(12, 4, 0, 4));
        list.add(label);
    }

    private void refreshView()
    {
        list.revalidate();
        list.repaint();
    }
}
