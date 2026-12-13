package com.fliphelper;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Scores a flip from 0 (safe) to 100 (risky) using up to 7 days of hourly Wiki price data.
 * Four parts, each worth up to 25 points: price volatility, how consistently the margin
 * is profitable, how big the order is against normal volume, and whether you would be
 * buying into a spike or a falling price.
 */
final class RiskScorer
{
    private RiskScorer() {}

    static Risk score(JsonArray data, Flip flip)
    {
        int n = data.size();
        int from = Math.max(0, n - 168);
        List<Double> mids = new ArrayList<>();
        List<Double> volumes = new ArrayList<>();
        List<Double> margins = new ArrayList<>();
        int hours = 0;
        int profitable = 0;

        for (int i = from; i < n; i++)
        {
            JsonObject p = data.get(i).getAsJsonObject();
            long hi = FlipHelperPlugin.num(p, "avgHighPrice");
            long lo = FlipHelperPlugin.num(p, "avgLowPrice");
            if (hi <= 0 || lo <= 0)
            {
                continue;
            }
            mids.add((hi + lo) / 2.0);
            volumes.add((double) Math.min(FlipHelperPlugin.num(p, "highPriceVolume"),
                FlipHelperPlugin.num(p, "lowPriceVolume")));
            long margin = hi - FlipHelperPlugin.tax(hi, flip.taxFree) - lo;
            hours++;
            if (margin > 0)
            {
                profitable++;
                margins.add((double) margin);
            }
        }
        if (hours < 24)
        {
            return null;
        }

        List<String> notes = new ArrayList<>();

        // 1. Volatility: spread of hour to hour price changes (0.02 = 2% per hour is the ceiling)
        List<Double> returns = new ArrayList<>();
        for (int i = 1; i < mids.size(); i++)
        {
            returns.add(Math.log(mids.get(i) / mids.get(i - 1)));
        }
        double volatility = stdev(returns);
        double volatilityScore = clamp(volatility / 0.02) * 25;
        if (volatilityScore > 12)
        {
            notes.add(String.format("Price swings about %.1f%% per hour", volatility * 100));
        }

        // 2. Margin consistency: share of hours that were profitable, and whether today's margin is unusually wide
        double profitableShare = profitable / (double) hours;
        double marginScore = (1 - profitableShare) * 15;
        if (profitableShare < 0.7)
        {
            notes.add(String.format("Only profitable in %.0f%% of recent hours", profitableShare * 100));
        }
        if (!margins.isEmpty())
        {
            double typical = median(margins);
            double ratio = typical > 0 ? flip.margin / typical : 1;
            if (ratio > 1.5)
            {
                marginScore += clamp((ratio - 1.5) / 1.5) * 10;
                notes.add(String.format("Margin is %.1fx its usual size", ratio));
            }
        }

        // 3. Liquidity: your order size against a normal hour of trading
        double typicalVolume = Math.max(1, median(volumes));
        double share = flip.qty / typicalVolume;
        double liquidityScore = clamp(share / 0.5) * 25;
        if (share > 0.15)
        {
            notes.add(String.format("Order is about %.0f%% of a normal hour's volume", share * 100));
        }

        // 4. Price position: buying above the 24h median, or into a falling price
        int window = Math.min(24, mids.size());
        List<Double> day = mids.subList(mids.size() - window, mids.size());
        double dayMedian = median(day);
        double above = dayMedian > 0 ? (flip.buy - dayMedian) / dayMedian : 0;
        double positionScore = clamp(above / 0.05) * 12.5;
        if (above > 0.02)
        {
            notes.add(String.format("Buy price is %.1f%% above the 24h median", above * 100));
        }
        double start = average(day.subList(0, Math.min(3, window)));
        double end = average(day.subList(window - Math.min(3, window), window));
        double change = start > 0 ? (end - start) / start : 0;
        positionScore += clamp(-change / 0.05) * 12.5;
        if (change < -0.02)
        {
            notes.add(String.format("Price is down %.1f%% over 24h", -change * 100));
        }

        int total = (int) Math.round(volatilityScore + marginScore + liquidityScore + positionScore);
        if (notes.isEmpty())
        {
            notes.add("Stable price, steady margin and healthy volume");
        }
        return new Risk(Math.min(100, total), notes);
    }

    private static double clamp(double v)
    {
        return Math.max(0, Math.min(1, v));
    }

    private static double average(List<Double> values)
    {
        double sum = 0;
        for (double v : values)
        {
            sum += v;
        }
        return values.isEmpty() ? 0 : sum / values.size();
    }

    private static double stdev(List<Double> values)
    {
        if (values.size() < 2)
        {
            return 0;
        }
        double mean = average(values);
        double sum = 0;
        for (double v : values)
        {
            sum += (v - mean) * (v - mean);
        }
        return Math.sqrt(sum / (values.size() - 1));
    }

    private static double median(List<Double> values)
    {
        if (values.isEmpty())
        {
            return 0;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int mid = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(mid) : (sorted.get(mid - 1) + sorted.get(mid)) / 2;
    }
}
