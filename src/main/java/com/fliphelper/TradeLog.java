package com.fliphelper;

import com.google.gson.Gson;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Every fill we have seen, plus first-in-first-out profit matching of sells against earlier buys. */
class TradeLog
{
    private static final int MAX_TRADES = 3000;

    private final List<Trade> trades = new ArrayList<>();

    synchronized void load(String json, Gson gson)
    {
        Trade[] saved = gson.fromJson(json, Trade[].class);
        if (saved != null)
        {
            trades.addAll(Arrays.asList(saved));
        }
    }

    synchronized String toJson(Gson gson)
    {
        return gson.toJson(trades);
    }

    synchronized void add(Trade trade)
    {
        trades.add(trade);
        while (trades.size() > MAX_TRADES)
        {
            trades.remove(0);
        }
    }

    synchronized ProfitSummary summarize(long sessionStart, Predicate<String> taxFree, long now)
    {
        Map<Integer, Deque<long[]>> lots = new HashMap<>();
        Map<String, Long> byItem = new HashMap<>();
        List<ProfitSummary.Match> matches = new ArrayList<>();
        long all = 0;
        long session = 0;
        long day = 0;
        int sales = 0;

        for (Trade t : trades)
        {
            if (t.buy)
            {
                lots.computeIfAbsent(t.id, k -> new ArrayDeque<>()).addLast(new long[]{t.qty, t.price});
                continue;
            }
            Deque<long[]> queue = lots.get(t.id);
            long remaining = t.qty;
            long matched = 0;
            long cost = 0;
            while (remaining > 0 && queue != null && !queue.isEmpty())
            {
                long[] lot = queue.peekFirst();
                long take = Math.min(lot[0], remaining);
                cost += take * lot[1];
                matched += take;
                lot[0] -= take;
                remaining -= take;
                if (lot[0] == 0)
                {
                    queue.pollFirst();
                }
            }
            if (matched == 0)
            {
                continue; // sold something we never saw bought, so profit is unknown
            }
            long tax = FlipHelperPlugin.tax(t.price, taxFree.test(t.name));
            long profit = matched * (t.price - tax) - cost;
            all += profit;
            if (t.time >= sessionStart)
            {
                session += profit;
            }
            if (t.time >= now - 24L * 3600_000L)
            {
                day += profit;
            }
            sales++;
            byItem.merge(t.name, profit, Long::sum);
            matches.add(new ProfitSummary.Match(t.name, matched, profit, t.time));
        }

        double hours = Math.max(0.05, (now - sessionStart) / 3_600_000.0);
        List<ProfitSummary.ItemProfit> top = new ArrayList<>();
        for (Map.Entry<String, Long> e : byItem.entrySet())
        {
            top.add(new ProfitSummary.ItemProfit(e.getKey(), e.getValue()));
        }
        top.sort(Comparator.comparingLong((ProfitSummary.ItemProfit i) -> i.profit).reversed());

        List<ProfitSummary.Match> recent = new ArrayList<>();
        for (int i = matches.size() - 1; i >= 0 && recent.size() < 8; i--)
        {
            recent.add(matches.get(i));
        }
        return new ProfitSummary(session, day, all, session / hours, sales,
            new ArrayList<>(top.subList(0, Math.min(5, top.size()))), recent);
    }
}
