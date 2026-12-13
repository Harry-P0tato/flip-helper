package com.fliphelper;

/** What the Offers tab shows for one slot. level: 0 on track, 1 needs attention, 2 complete, 3 cancelled. */
class OfferInfo
{
    final int slot;
    final boolean empty;
    final int itemId;
    final String name;
    final boolean buy;
    final long price;
    final long total;
    final long sold;
    final String status;
    final String advice;
    final int level;

    OfferInfo(int slot, boolean empty, int itemId, String name, boolean buy, long price, long total, long sold,
              String status, String advice, int level)
    {
        this.slot = slot;
        this.empty = empty;
        this.itemId = itemId;
        this.name = name;
        this.buy = buy;
        this.price = price;
        this.total = total;
        this.sold = sold;
        this.status = status;
        this.advice = advice;
        this.level = level;
    }

    static OfferInfo empty(int slot)
    {
        return new OfferInfo(slot, true, 0, "", false, 0, 0, 0, "", "", 0);
    }
}
