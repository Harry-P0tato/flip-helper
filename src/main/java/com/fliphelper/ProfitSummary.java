package com.fliphelper;

import java.util.List;

class ProfitSummary
{
    static class Match
    {
        final String name;
        final long qty;
        final long profit;
        final long time;

        Match(String name, long qty, long profit, long time)
        {
            this.name = name;
            this.qty = qty;
            this.profit = profit;
            this.time = time;
        }
    }

    static class ItemProfit
    {
        final String name;
        final long profit;

        ItemProfit(String name, long profit)
        {
            this.name = name;
            this.profit = profit;
        }
    }

    final long session;
    final long last24h;
    final long allTime;
    final double gpPerHour;
    final int sales;
    final List<ItemProfit> top;
    final List<Match> recent;

    ProfitSummary(long session, long last24h, long allTime, double gpPerHour, int sales,
                  List<ItemProfit> top, List<Match> recent)
    {
        this.session = session;
        this.last24h = last24h;
        this.allTime = allTime;
        this.gpPerHour = gpPerHour;
        this.sales = sales;
        this.top = top;
        this.recent = recent;
    }
}
