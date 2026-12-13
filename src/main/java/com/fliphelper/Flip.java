package com.fliphelper;

import java.util.List;

class Flip
{
    enum Trend { RISING, FLAT, FALLING, UNKNOWN }

    final int id;
    final String name;
    final long buy, sell, qty, margin, profit;
    final double roi;
    final double gpPerHour;
    final Trend trend;
    final List<String> warnings;
    final boolean taxFree;
    final long limitLeft;   // -1 when we have not seen you buy this item recently
    final long resetMs;
    volatile Risk risk;

    Flip(int id, String name, long buy, long sell, long qty, long margin, double roi, Trend trend,
         List<String> warnings, boolean taxFree, double gpPerHour, long limitLeft, long resetMs)
    {
        this.id = id;
        this.name = name;
        this.buy = buy;
        this.sell = sell;
        this.qty = qty;
        this.margin = margin;
        this.profit = margin * qty;
        this.roi = roi;
        this.trend = trend;
        this.warnings = warnings;
        this.taxFree = taxFree;
        this.gpPerHour = gpPerHour;
        this.limitLeft = limitLeft;
        this.resetMs = resetMs;
    }

    /** Estimated gp per hour, reduced by up to half for risky trades. Unscored trades take a small haircut. */
    double rank()
    {
        Risk r = risk;
        double factor = r == null ? 0.85 : 1 - 0.5 * r.score / 100.0;
        return gpPerHour * factor;
    }
}
