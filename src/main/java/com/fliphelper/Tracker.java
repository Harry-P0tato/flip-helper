package com.fliphelper;

/** Follows the 8 Grand Exchange slots and turns offer updates into individual fills. */
class Tracker
{
    static class Offer
    {
        final int slot;
        final int itemId;
        final String name;
        final boolean buy;
        final long price;
        final long total;
        final long startMs;
        long sold;
        long spent;
        long lastFillMs;
        boolean done;
        boolean cancelled;
        boolean notified;

        Offer(int slot, int itemId, String name, boolean buy, long price, long total, long sold, long spent, long now)
        {
            this.slot = slot;
            this.itemId = itemId;
            this.name = name;
            this.buy = buy;
            this.price = price;
            this.total = total;
            this.sold = sold;
            this.spent = spent;
            this.startMs = now;
            this.lastFillMs = now;
        }

        Offer copy()
        {
            Offer o = new Offer(slot, itemId, name, buy, price, total, sold, spent, startMs);
            o.lastFillMs = lastFillMs;
            o.done = done;
            o.cancelled = cancelled;
            o.notified = notified;
            return o;
        }
    }

    static class Fill
    {
        final int itemId;
        final String name;
        final boolean buy;
        final long qty;
        final long price;

        Fill(int itemId, String name, boolean buy, long qty, long price)
        {
            this.itemId = itemId;
            this.name = name;
            this.buy = buy;
            this.qty = qty;
            this.price = price;
        }
    }

    private final Offer[] slots = new Offer[8];

    synchronized void clear(int slot)
    {
        if (slot >= 0 && slot < slots.length)
        {
            slots[slot] = null;
        }
    }

    synchronized void clearAll()
    {
        for (int i = 0; i < slots.length; i++)
        {
            slots[i] = null;
        }
    }

    synchronized boolean isDone(int slot)
    {
        return slot >= 0 && slot < slots.length && slots[slot] != null && slots[slot].done;
    }

    synchronized void markNotified(int slot)
    {
        if (slot >= 0 && slot < slots.length && slots[slot] != null)
        {
            slots[slot].notified = true;
        }
    }

    synchronized int activeCount()
    {
        int n = 0;
        for (Offer o : slots)
        {
            if (o != null)
            {
                n++;
            }
        }
        return n;
    }

    synchronized Offer[] copy()
    {
        Offer[] out = new Offer[slots.length];
        for (int i = 0; i < slots.length; i++)
        {
            out[i] = slots[i] == null ? null : slots[i].copy();
        }
        return out;
    }

    /** With baseline set, the offer's current progress is taken as already known and no fill is reported. */
    synchronized Fill update(int slot, int itemId, String name, boolean buy, long price, long total,
                             long sold, long spent, boolean done, boolean cancelled, boolean baseline, long now)
    {
        if (slot < 0 || slot >= slots.length)
        {
            return null;
        }
        Offer o = slots[slot];
        if (o == null || o.itemId != itemId || o.buy != buy)
        {
            o = new Offer(slot, itemId, name, buy, price, total, baseline ? sold : 0, baseline ? spent : 0, now);
            slots[slot] = o;
        }
        Fill fill = null;
        long delta = sold - o.sold;
        if (delta > 0)
        {
            long gp = spent - o.spent;
            fill = new Fill(itemId, name, buy, delta, Math.max(1, gp / delta));
            o.sold = sold;
            o.spent = spent;
            o.lastFillMs = now;
        }
        o.done = done;
        o.cancelled = cancelled;
        return fill;
    }
}
