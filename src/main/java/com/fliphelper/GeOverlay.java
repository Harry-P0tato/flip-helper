package com.fliphelper;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

/** Shows suggested prices while the Grand Exchange offer screen is open. Display only, it never clicks or types. */
class GeOverlay extends OverlayPanel
{
    private static final int GE_GROUP = 465;
    private static final int CURRENT_GE_ITEM_VARP = 1151;

    private final FlipHelperPlugin plugin;
    private final Client client;
    private final FlipHelperConfig config;

    GeOverlay(FlipHelperPlugin plugin, Client client, FlipHelperConfig config)
    {
        super(plugin);
        this.plugin = plugin;
        this.client = client;
        this.config = config;
        setPosition(OverlayPosition.TOP_LEFT);
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        if (!config.showOverlay())
        {
            return null;
        }
        Widget window = client.getWidget(GE_GROUP, 0);
        if (window == null || window.isHidden())
        {
            return null;
        }
        int itemId = client.getVarpValue(CURRENT_GE_ITEM_VARP);
        if (itemId <= 0)
        {
            return null;
        }
        List<String[]> lines = plugin.quote(itemId);
        if (lines.isEmpty())
        {
            return null;
        }
        panelComponent.getChildren().add(TitleComponent.builder().text("Flip Helper").color(ColorScheme.BRAND_ORANGE).build());
        for (String[] line : lines)
        {
            panelComponent.getChildren().add(LineComponent.builder().left(line[0]).right(line[1]).build());
        }
        return super.render(graphics);
    }
}
