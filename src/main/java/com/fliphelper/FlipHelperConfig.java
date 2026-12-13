package com.fliphelper;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("fliphelper")
public interface FlipHelperConfig extends Config
{
    enum RiskFilter
    {
        ANY("Any risk"),
        MEDIUM("Medium or lower"),
        LOW("Low only");

        private final String label;

        RiskFilter(String label)
        {
            this.label = label;
        }

        @Override
        public String toString()
        {
            return label;
        }
    }

    @ConfigItem(position = 1, keyName = "autoCash", name = "Use inventory coins", description = "Use the coins and platinum tokens in your inventory as your cash stack when you are carrying any")
    default boolean autoCash() { return true; }

    @ConfigItem(position = 2, keyName = "cash", name = "Cash stack (gp)", description = "Gold available per flip, used when inventory coins are off or you carry none")
    default int cash() { return 1_000_000; }

    @ConfigItem(position = 3, keyName = "maxItemShare", name = "Max % of cash per item", description = "Caps how much of your cash one item can use, so one crash cannot sink you")
    default int maxItemShare() { return 25; }

    @ConfigItem(position = 4, keyName = "geSlots", name = "Grand Exchange slots", description = "8 for members, 3 for free to play")
    default int geSlots() { return 8; }

    @ConfigItem(position = 5, keyName = "staleMinutes", name = "Stale offer after (min)", description = "Minutes without a fill before an offer is flagged")
    default int staleMinutes() { return 10; }

    @ConfigItem(position = 6, keyName = "notifyOffers", name = "Offer notifications", description = "Notify when an offer completes or needs attention. Uses RuneLite's notification settings")
    default boolean notifyOffers() { return true; }

    @ConfigItem(position = 7, keyName = "showOverlay", name = "Show Grand Exchange overlay", description = "Show suggested prices while you set up an offer. Information only")
    default boolean showOverlay() { return true; }

    @ConfigItem(position = 8, keyName = "minVolume", name = "Min hourly volume", description = "Skip thinly traded items")
    default int minVolume() { return 100; }

    @ConfigItem(position = 9, keyName = "maxAge", name = "Max price age (min)", description = "Skip stale prices")
    default int maxAge() { return 15; }

    @ConfigItem(position = 10, keyName = "maxRoi", name = "Max ROI %", description = "Skip suspicious outlier margins")
    default int maxRoi() { return 20; }

    @ConfigItem(position = 11, keyName = "results", name = "Suggestions shown", description = "Number of items listed")
    default int results() { return 15; }

    @ConfigItem(position = 12, keyName = "hideFalling", name = "Hide falling items", description = "Hide downward trends")
    default boolean hideFalling() { return true; }

    @ConfigItem(position = 13, keyName = "exempt", name = "Tax-exempt items", description = "Comma-separated names; check against the in-game list")
    default String exempt()
    {
        return "Old school bond,Chisel,Hammer,Saw,Spade,Rake,Secateurs,Seed dibber,Watering can,Gardening trowel";
    }

    @ConfigItem(keyName = "minProfit", name = "Min profit", description = "Set from the panel", hidden = true)
    default int minProfit() { return 0; }

    @ConfigItem(keyName = "maxRisk", name = "Max risk", description = "Set from the panel", hidden = true)
    default RiskFilter maxRisk() { return RiskFilter.ANY; }
}
