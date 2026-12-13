package com.fliphelper;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.util.HashMap;
import java.util.Map;

/** Tracks the 4 hour Grand Exchange buy limit window for each item from the buys we have seen. */
class LimitTracker
{
    static final long WINDOW_MS = 4L * 3600_000L;

    private final Map<Integer, long[]> windows = new HashMap<>(); // item -> {window start, bought}

    synchronized void load(String json, Gson gson)
    {
        Map<Integer, long[]> saved = gson.fromJson(json, new TypeToken<Map<Integer, long[]>>() {}.getType());
        if (saved != null)
        {
            windows.putAll(saved);
        }
    }

    synchronized String toJson(Gson gson, long now)
    {
        windows.values().removeIf(w -> now - w[0] >= WINDOW_MS);
        return gson.toJson(windows);
    }

    synchronized void onBuy(int id, long qty, long now)
    {
        long[] w = windows.get(id);
        if (w == null || now - w[0] >= WINDOW_MS)
        {
            windows.put(id, new long[]{now, qty});
        }
        else
        {
            w[1] += qty;
        }
    }

    synchronized boolean tracked(int id, long now)
    {
        long[] w = windows.get(id);
        return w != null && now - w[0] < WINDOW_MS;
    }

    synchronized long remaining(int id, long limit, long now)
    {
        long[] w = windows.get(id);
        if (w == null || now - w[0] >= WINDOW_MS)
        {
            return limit;
        }
        return Math.max(0, limit - w[1]);
    }

    synchronized long resetMs(int id, long now)
    {
        long[] w = windows.get(id);
        if (w == null || now - w[0] >= WINDOW_MS)
        {
            return 0;
        }
        return w[0] + WINDOW_MS - now;
    }
}
